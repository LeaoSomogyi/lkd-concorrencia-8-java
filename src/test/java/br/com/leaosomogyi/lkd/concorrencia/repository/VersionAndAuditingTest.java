package br.com.leaosomogyi.lkd.concorrencia.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Date;
import java.util.List;

import org.bson.Document;
import org.bson.types.Decimal128;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;
import br.com.leaosomogyi.lkd.concorrencia.support.MutableClock;
import br.com.leaosomogyi.lkd.concorrencia.support.RecordingMongo;

/** O que {@code @Version}, {@code @CreatedDate} e {@code @LastModifiedDate} fazem com o documento gravado. */
class VersionAndAuditingTest {

    private static final String ID = "665f1c2e8a1b2c3d4e5f6a7b";

    private final MutableClock clock = new MutableClock();
    private final RecordingMongo mongo = new RecordingMongo(clock);
    private final ProductRepository repository = mongo.repository();

    @AfterEach
    void close() {
        mongo.close();
    }

    @Test
    void insertWritesTheSharedDocumentFormat() {
        Product saved = repository.insert(new Product("Teclado", "KB-001", new BigDecimal("199.90"), 10));

        Document document = mongo.call("insertOne").document(0);
        assertThat(withoutId(document).toJson()).isEqualTo(new Document("name", "Teclado").append("sku", "KB-001")
                .append("price", Decimal128.parse("199.90")).append("stock", 10)
                .append("createdAt", Date.from(MutableClock.START)).append("updatedAt", Date.from(MutableClock.START))
                .append("version", 0L).toJson()); // mesma ordem, sem _class
        assertThat(document.get("version")).isInstanceOf(Long.class);
        assertThat(saved.getId()).isEqualTo(document.getObjectId("_id").toHexString());
        assertThat(saved.getVersion()).isZero();
        assertThat(saved.getCreatedAt()).isEqualTo(saved.getUpdatedAt()).isEqualTo(MutableClock.START);
    }

    @Test
    void saveFiltersByVersionIncrementsItAndTouchesUpdatedAt() {
        clock.advance(Duration.ofMinutes(5));

        Product saved = repository.save(stored(0L));

        assertThat(mongo.call("replaceOne").document(0))
                .isEqualTo(new Document("_id", new ObjectId(ID)).append("version", 0L));
        Document replacement = mongo.call("replaceOne").document(1);
        assertThat(replacement.get("version")).isEqualTo(1L);
        assertThat(replacement.get("createdAt")).isEqualTo(Date.from(MutableClock.START));
        assertThat(replacement.get("updatedAt")).isEqualTo(Date.from(clock.instant()));
        assertThat(saved.getVersion()).isEqualTo(1);
    }

    @Test
    void saveWithAStaleVersionThrows() {
        mongo.matched = 0;

        assertThatThrownBy(() -> repository.save(stored(3L))).isInstanceOf(OptimisticLockingFailureException.class);
    }

    /** Pegadinha: documento antigo carregado, sem {@code version}, e salvo com {@code save()} vira um INSERT. */
    @Test
    void saveWithoutAVersionIsAnInsert() {
        repository.save(stored(null));

        assertThat(mongo.methods()).containsExactly("insertOne");
    }

    @Test
    void updateUnversionedCreatesTheVersion() {
        mongo.modified = new Document("_id", new ObjectId(ID)).append("name", "Teclado").append("version", 1L);

        assertThat(repository.updateUnversioned(stored(null)).orElseThrow().getVersion()).isEqualTo(1);

        assertThat(mongo.call("findOneAndUpdate").document(0))
                .isEqualTo(new Document("_id", new ObjectId(ID)).append("version", new Document("$exists", false)));
        Document update = mongo.call("findOneAndUpdate").document(1);
        assertThat(update.get("$inc")).isEqualTo(new Document("version", 1L));
        assertThat(update.get("$set", Document.class))
                .containsEntry("price", Decimal128.parse("199.90"))
                .containsEntry("updatedAt", Date.from(MutableClock.START))
                .doesNotContainKey("createdAt");
    }

    /** Documento dos posts 1 a 6: ler não pode quebrar. */
    @Test
    void documentsFromOlderPostsAreReadable() {
        mongo.found = List.of(new Document("_id", new ObjectId(ID)).append("name", "Antigo").append("sku", "KB-001")
                .append("price", Decimal128.parse("10.00")).append("stock", 1).append("createdAt", new Date(0)));

        Product product = repository.findById(ID).orElseThrow();

        assertThat(product.getVersion()).isNull();
        assertThat(product.getUpdatedAt()).isNull();
        assertThat(product.getPrice()).isEqualTo("10.00");
    }

    private static Product stored(Long version) {
        Product product = new Product("Teclado", "KB-001", new BigDecimal("199.90"), 10);
        product.setId(ID);
        product.setCreatedAt(MutableClock.START);
        product.setUpdatedAt(MutableClock.START);
        product.setVersion(version);
        return product;
    }

    private static Document withoutId(Document document) {
        Document copy = new Document(document);
        copy.remove("_id");
        return copy;
    }
}
