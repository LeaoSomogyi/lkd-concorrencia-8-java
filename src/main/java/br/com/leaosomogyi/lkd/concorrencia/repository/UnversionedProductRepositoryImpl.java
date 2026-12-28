package br.com.leaosomogyi.lkd.concorrencia.repository;

import java.time.Clock;
import java.util.Optional;

import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;

/** Implementação do fragmento, com {@code MongoTemplate}. */
class UnversionedProductRepositoryImpl implements UnversionedProductRepository {

    private final MongoOperations mongo;
    private final Clock clock;

    UnversionedProductRepositoryImpl(MongoOperations mongo, Clock clock) {
        this.mongo = mongo;
        this.clock = clock;
    }

    /**
     * O {@code save()} não serve para um documento sem {@code version}: com {@code version == null} ele faz um INSERT (chave
     * duplicada em {@code _id}), e com {@code version == 0} filtra por {@code version: 0}, que não casa com campo ausente.
     * O {@code $inc} que o {@code findAndModify} acrescenta sozinho cria o campo com 1. O {@code updatedAt} é à mão: a
     * auditoria age sobre entidades salvas.
     */
    @Override
    public Optional<Product> updateUnversioned(Product product) {
        Query query = new Query(Criteria.where(Product::getId).is(product.getId())
                .and(Product::getVersion).exists(false));
        Update update = new Update()
                .set(Product::getName, product.getName())
                .set(Product::getSku, product.getSku())
                .set(Product::getPrice, product.getPrice())
                .set(Product::getStock, product.getStock())
                .set(Product::getUpdatedAt, clock.instant());
        // O padrão do Mongo é devolver o documento ANTES da alteração.
        FindAndModifyOptions returnNew = FindAndModifyOptions.options().returnNew(true);
        return Optional.ofNullable(mongo.findAndModify(query, update, returnNew, Product.class));
    }
}
