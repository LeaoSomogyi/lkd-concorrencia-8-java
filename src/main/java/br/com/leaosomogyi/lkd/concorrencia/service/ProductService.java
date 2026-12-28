package br.com.leaosomogyi.lkd.concorrencia.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.stereotype.Service;

import br.com.leaosomogyi.lkd.concorrencia.domain.DuplicateSkuException;
import br.com.leaosomogyi.lkd.concorrencia.domain.InvalidSortException;
import br.com.leaosomogyi.lkd.concorrencia.domain.Product;
import br.com.leaosomogyi.lkd.concorrencia.domain.ProductNotFoundException;
import br.com.leaosomogyi.lkd.concorrencia.domain.VersionConflictException;
import br.com.leaosomogyi.lkd.concorrencia.dto.ProductRequest;
import br.com.leaosomogyi.lkd.concorrencia.dto.ProductResponse;
import br.com.leaosomogyi.lkd.concorrencia.dto.ProductUpdateRequest;
import br.com.leaosomogyi.lkd.concorrencia.repository.ProductRepository;

/**
 * Regras do catálogo, e o ÚNICO lugar que traduz exceção do Spring Data para exceção do domínio. Os tipos são os do Spring
 * ({@code org.springframework.dao}), iguais para qualquer banco: o driver do Mongo não aparece aqui.
 */
@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository repository;

    public ProductService(ProductRepository repository) {
        this.repository = repository;
    }

    /** @throws InvalidSortException se o {@code sort} citar um campo fora da lista branca */
    public PagedModel<ProductResponse> findAll(Pageable pageable) {
        Pageable checked = SortWhitelist.apply(pageable);
        // O driver recebe o skip como int. Uma página além de 2^31 é sempre vazia, então só contamos.
        return toModel(checked.getOffset() > Integer.MAX_VALUE
                ? new PageImpl<>(List.of(), checked, repository.count())
                : repository.findAll(checked));
    }

    /** @throws ProductNotFoundException se não existe (ou o id nem é ObjectId) */
    public ProductResponse findById(String id) {
        return ProductResponse.from(load(id));
    }

    /** Sem {@code createdAt}, {@code updatedAt} nem {@code version} à vista: a auditoria e o {@code @Version} preenchem. */
    public ProductResponse create(ProductRequest request) {
        Product product = new Product(request.name(), request.sku(), request.price(), request.stock());
        try {
            Product saved = repository.insert(product);
            log.info("Product created id={} sku={}", saved.getId(), saved.getSku());
            return ProductResponse.from(saved);
        } catch (DuplicateKeyException ex) {
            throw new DuplicateSkuException(request.sku());
        }
    }

    /**
     * Concorrência otimista: grava só se o documento ainda estiver na versão que o cliente leu.
     * <p>
     * Por que carregar a entidade em vez de montar uma nova com os dados do request? O {@code save()} substitui o documento
     * inteiro: uma entidade nova apagaria o {@code createdAt}.
     */
    public ProductResponse update(String id, ProductUpdateRequest request) {
        Product product = load(id);
        boolean unversioned = product.getVersion() == null; // documento anterior ao post #7

        product.setName(request.name());
        product.setSku(request.sku());
        product.setPrice(request.price());
        product.setStock(request.stock());

        try {
            Product saved = unversioned ? saveUnversioned(product, request) : saveVersioned(product, request);
            log.info("Product updated id={} version={}", id, saved.getVersion());
            return ProductResponse.from(saved);
        } catch (OptimisticLockingFailureException ex) {
            throw new VersionConflictException(id, request.version());
        } catch (DuplicateKeyException ex) {
            // Manter o próprio SKU não cai aqui: para o índice, é o mesmo documento.
            throw new DuplicateSkuException(request.sku());
        }
    }

    /**
     * A versão que vale é a do CLIENTE, não a que acabamos de carregar. O {@code save()} filtra por {@code _id} e
     * {@code version}, grava {@code version + 1} e, se nada casou, lança {@code OptimisticLockingFailureException}.
     */
    private Product saveVersioned(Product product, ProductUpdateRequest request) {
        product.setVersion(request.version());
        return repository.save(product);
    }

    private Product saveUnversioned(Product product, ProductUpdateRequest request) {
        if (request.version() != 0) { // para o cliente, documento sem version é a versão 0
            throw new VersionConflictException(product.getId(), request.version());
        }
        return repository.updateUnversioned(product)
                .orElseThrow(() -> new VersionConflictException(product.getId(), request.version()));
    }

    public void delete(String id) {
        if (repository.deleteProductById(id) == 0) {
            throw ProductNotFoundException.byId(id);
        }
        log.info("Product deleted id={}", id);
    }

    /** Id que não é ObjectId não precisa de checagem: o Spring Data consulta a string como veio, e nada casa. */
    private Product load(String id) {
        return repository.findById(id).orElseThrow(() -> ProductNotFoundException.byId(id));
    }

    /** {@link PagedModel} é o formato estável do Spring Data: {@code { content, page: { size, number, ... } }}. */
    private static PagedModel<ProductResponse> toModel(Page<Product> page) {
        return new PagedModel<>(page.map(ProductResponse::from));
    }
}
