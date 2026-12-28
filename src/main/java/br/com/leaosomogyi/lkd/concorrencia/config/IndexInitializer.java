package br.com.leaosomogyi.lkd.concorrencia.config;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexResolver;
import org.springframework.stereotype.Component;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;

/**
 * Cria no startup os índices DECLARADOS na entidade ({@code @Indexed}). O {@link IndexResolver} do Spring Data
 * ({@code MongoPersistentEntityIndexResolver}) lê as anotações; aqui só os aplicamos.
 * <p>
 * Por que não {@code spring.data.mongodb.auto-index-creation: true}? Ela é desligada por padrão desde o Spring Data 3.0, e
 * criar índice é uma decisão de operação: numa coleção grande, custa. Este caminho explícito é o que a documentação
 * recomenda, e deixa tratar SKUs repetidos sem derrubar o app.
 * <p>
 * Equivalente .NET: um {@code IHostedService} com {@code CreateIndexModel} e expressões ({@code p => p.Sku}).
 */
@Component
public class IndexInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IndexInitializer.class);

    private final MongoOperations mongo;

    public IndexInitializer(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> created = new ArrayList<>();
        // Um comando por índice: se o sku_unique falhar por dados antigos, o price_asc é criado do mesmo jeito.
        for (IndexDefinition index : declaredIndexes()) {
            String name = index.getIndexOptions().getString("name");
            if (create(index, name)) {
                created.add(name);
            }
        }
        log.info("Índices garantidos: {}", String.join(", ", created));
    }

    private Iterable<? extends IndexDefinition> declaredIndexes() {
        return IndexResolver.create(mongo.getConverter().getMappingContext()).resolveIndexFor(Product.class);
    }

    private boolean create(IndexDefinition index, String name) {
        try {
            mongo.indexOps(Product.class).createIndex(index);
            return true;
        } catch (DuplicateKeyException ex) {
            // Só os DADOS repetidos (código 11000) chegam aqui. Conflito de DEFINIÇÃO (85 e 86) vira a classe mãe,
            // DataIntegrityViolationException, e derruba o startup, como qualquer outro erro.
            log.warn("O índice {} NÃO foi criado: a coleção products já tem valores repetidos. O app sobe mesmo assim, mas "
                    + "SKU duplicado não vai virar 409. Para resolver, apague o volume: docker compose down -v. Causa: {}",
                    name, ex.getMessage());
            return false;
        }
    }
}
