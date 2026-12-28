package br.com.leaosomogyi.lkd.concorrencia.repository;

import org.springframework.data.mongodb.repository.MongoRepository;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;

/**
 * O CRUD gerado pelo Spring Data (assunto do post #7). O driver por baixo é o SÍNCRONO: cada chamada bloqueia a thread até o
 * Mongo responder. Com virtual threads isso deixa de custar uma thread do sistema; no .NET, o mesmo efeito pede a versão
 * {@code Async} de cada método.
 */
public interface ProductRepository extends MongoRepository<Product, String>, UnversionedProductRepository {

    /**
     * {@code deleteMany({ _id: ? })}, devolvendo quantos saíram. O {@code deleteById} pronto é {@code void}: não diz se o
     * produto existia, e o 404 precisaria de outra consulta.
     */
    long deleteProductById(String id);
}
