package br.com.leaosomogyi.lkd.concorrencia.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonString;
import org.bson.Document;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mongodb.core.index.IndexDefinition;
import org.springframework.data.mongodb.core.index.IndexResolver;

import com.mongodb.MongoCommandException;
import com.mongodb.ServerAddress;
import com.mongodb.client.model.IndexOptions;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;
import br.com.leaosomogyi.lkd.concorrencia.support.MutableClock;
import br.com.leaosomogyi.lkd.concorrencia.support.RecordingMongo;

/** Os índices declarados com {@code @Indexed}, do jeito que chegam ao driver. */
class IndexInitializerTest {

    private final RecordingMongo mongo = new RecordingMongo(new MutableClock());
    private final IndexInitializer initializer = new IndexInitializer(mongo.template());

    @AfterEach
    void close() {
        mongo.close();
    }

    /** Uma opção a mais ({@code sparse: false}, {@code background}) daria IndexOptionsConflict com o índice do app .NET. */
    @Test
    void theAnnotationsDeclareExactlyTheSharedIndexes() {
        List<Document> definitions = new ArrayList<>();
        for (IndexDefinition index : IndexResolver.create(RecordingMongo.converter().getMappingContext())
                .resolveIndexFor(Product.class)) {
            definitions.add(new Document("key", index.getIndexKeys()).append("options", index.getIndexOptions()));
        }

        assertThat(definitions).containsExactly(
                new Document("key", new Document("sku", 1))
                        .append("options", new Document("name", "sku_unique").append("unique", true)),
                new Document("key", new Document("price", 1)).append("options", new Document("name", "price_asc")));
    }

    @Test
    void eachIndexIsCreatedInItsOwnCommand() {
        initializer.run(null);

        List<RecordingMongo.Call> calls = mongo.calls("createIndex");
        assertThat(calls).hasSize(2);
        assertThat(calls.get(0).document(0)).isEqualTo(new Document("sku", 1));
        assertThat(((IndexOptions) calls.get(0).args().get(1)).isUnique()).isTrue();
        assertThat(calls.get(1).document(0)).isEqualTo(new Document("price", 1));
        assertThat(((IndexOptions) calls.get(1).args().get(1)).isUnique()).isFalse();
        assertThat(((IndexOptions) calls.get(1).args().get(1)).isSparse()).isFalse();
        assertThat(((IndexOptions) calls.get(1).args().get(1)).isBackground()).isFalse();
    }

    @Test
    void repeatedSkusAreOnlyAWarningAndTheOtherIndexIsStillCreated() {
        mongo.indexFailures.put("sku_unique", mongoError(11000, "E11000 duplicate key error collection"));

        initializer.run(null);

        assertThat(mongo.calls("createIndex")).hasSize(2);
    }

    /** Definição diferente da existente (85, 86) também é "violação de integridade" para o Spring, mas não pode ser engolida. */
    @ParameterizedTest
    @ValueSource(ints = {85, 86})
    void aConflictingDefinitionStopsTheStartup(int code) {
        mongo.indexFailures.put("price_asc", mongoError(code, "IndexOptionsConflict"));

        assertThatThrownBy(() -> initializer.run(null)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private static MongoCommandException mongoError(int code, String message) {
        return new MongoCommandException(new BsonDocument("ok", new BsonInt32(0))
                .append("code", new BsonInt32(code))
                .append("errmsg", new BsonString(message)), new ServerAddress());
    }
}
