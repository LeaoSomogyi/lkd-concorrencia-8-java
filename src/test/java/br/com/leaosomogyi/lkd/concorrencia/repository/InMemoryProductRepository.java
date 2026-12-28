package br.com.leaosomogyi.lkd.concorrencia.repository;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;

/**
 * Fake em memória com as regras que importam para a API: índice único, {@code @Version} e auditoria. Que o Spring Data de
 * verdade se comporta assim é assunto do {@code VersionAndAuditingTest}.
 * <p>
 * Um {@code MongoRepository} tem mais de vinte métodos, e o app usa sete. Em vez de implementar todos, {@link #asRepository()}
 * faz o mesmo que o Spring Data: um proxy da interface que procura o método pelo nome. Guarda e devolve CÓPIAS, como um banco.
 */
public class InMemoryProductRepository implements UnversionedProductRepository {

    private static final Map<String, Comparator<Product>> ORDER = Map.of(
            "id", Comparator.comparing(Product::getId),
            "name", Comparator.comparing(Product::getName),
            "price", Comparator.comparing(Product::getPrice),
            "stock", Comparator.comparing(Product::getStock),
            "createdAt", Comparator.comparing(Product::getCreatedAt));

    private final Map<String, Product> store = new TreeMap<>();
    private final Clock clock;

    private Pageable lastPageable;
    private RuntimeException countFailure;

    public InMemoryProductRepository(Clock clock) {
        this.clock = clock;
    }

    public ProductRepository asRepository() {
        return (ProductRepository) Proxy.newProxyInstance(ProductRepository.class.getClassLoader(),
                new Class<?>[] {ProductRepository.class}, (proxy, method, args) -> {
                    int count = args == null ? 0 : args.length;
                    Method target = Arrays.stream(InMemoryProductRepository.class.getMethods())
                            .filter(m -> m.getName().equals(method.getName()) && m.getParameterCount() == count)
                            .findFirst()
                            .orElseThrow(() -> new UnsupportedOperationException("Não implementado no fake: " + method));
                    try {
                        return target.invoke(this, args);
                    } catch (InvocationTargetException ex) {
                        throw ex.getCause();
                    }
                });
    }

    // ------------------------------------------------------------------------------------ apoio aos testes

    public synchronized void clear() {
        store.clear();
        lastPageable = null;
        countFailure = null;
    }

    /** Documento gravado antes do post #7: sem {@code version} e sem {@code updatedAt}. */
    public String insertUnversioned(String sku) {
        Product product = new Product("Antigo", sku, new BigDecimal("10.00"), 3);
        product.setId(new ObjectId().toHexString());
        product.setCreatedAt(clock.instant());
        store.put(product.getId(), product);
        return product.getId();
    }

    /** O {@link Pageable} que chegou ao repository, depois do resolver do Spring e da lista branca. */
    public Pageable lastPageable() {
        return lastPageable;
    }

    /** O próximo {@link #count()}, e só ele, lança esta exceção: serve para derrubar um export no meio. */
    public synchronized void failNextCount(RuntimeException failure) {
        countFailure = failure;
    }

    // ------------------------------------------------------------------------------------ MongoRepository

    public synchronized Product insert(Product product) {
        checkSku(product);
        product.setId(new ObjectId().toHexString());
        product.setVersion(0L);
        product.setCreatedAt(clock.instant());
        product.setUpdatedAt(clock.instant());
        store.put(product.getId(), copy(product));
        return product;
    }

    public synchronized Product save(Product product) {
        Product current = store.get(product.getId());
        if (current == null || !product.getVersion().equals(current.getVersion())) {
            throw new OptimisticLockingFailureException("versão diferente");
        }
        checkSku(product);
        product.setVersion(product.getVersion() + 1);
        product.setUpdatedAt(clock.instant());
        store.put(product.getId(), copy(product));
        return product;
    }

    public synchronized Optional<Product> findById(String id) {
        return Optional.ofNullable(store.get(id)).map(InMemoryProductRepository::copy);
    }

    public Page<Product> findAll(Pageable pageable) {
        return page(pageable);
    }

    public synchronized long count() {
        RuntimeException failure = countFailure;
        countFailure = null;
        if (failure != null) {
            throw failure;
        }
        return store.size();
    }

    // ------------------------------------------------------------------------------------ ProductRepository

    public synchronized long deleteProductById(String id) {
        return store.remove(id) == null ? 0 : 1;
    }

    // ------------------------------------------------------------------------------------ UnversionedProductRepository

    @Override
    public synchronized Optional<Product> updateUnversioned(Product product) {
        Product current = store.get(product.getId());
        if (current == null || current.getVersion() != null) {
            return Optional.empty();
        }
        checkSku(product);
        product.setVersion(1L);
        product.setUpdatedAt(clock.instant());
        store.put(product.getId(), copy(product));
        return Optional.of(product);
    }

    // ------------------------------------------------------------------------------------

    private synchronized Page<Product> page(Pageable pageable) {
        lastPageable = pageable;
        Comparator<Product> comparator = (left, right) -> 0;
        for (Sort.Order order : pageable.getSort()) {
            Comparator<Product> next = ORDER.get(order.getProperty());
            comparator = comparator.thenComparing(order.isAscending() ? next : next.reversed());
        }
        List<Product> all = new ArrayList<>(store.values().stream().sorted(comparator).toList());
        return new PageImpl<>(all.stream().skip(pageable.getOffset()).limit(pageable.getPageSize())
                .map(InMemoryProductRepository::copy).toList(), pageable, all.size());
    }

    private void checkSku(Product product) {
        boolean taken = store.values().stream()
                .anyMatch(other -> other.getSku().equals(product.getSku()) && !other.getId().equals(product.getId()));
        if (taken) {
            throw new DuplicateKeyException("E11000 sku_unique");
        }
    }

    private static Product copy(Product source) {
        Product copy = new Product(source.getName(), source.getSku(), source.getPrice(), source.getStock());
        copy.setId(source.getId());
        copy.setCreatedAt(source.getCreatedAt());
        copy.setUpdatedAt(source.getUpdatedAt());
        copy.setVersion(source.getVersion());
        return copy;
    }
}
