package br.com.leaosomogyi.lkd.concorrencia.repository;

import static org.assertj.core.api.Assertions.assertThat;

import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import br.com.leaosomogyi.lkd.concorrencia.support.MutableClock;
import br.com.leaosomogyi.lkd.concorrencia.support.RecordingMongo;

/** O pouco do repository que o contrato usa além do CRUD pronto: a remoção que conta e o id que não é ObjectId. */
class GeneratedQueriesTest {

    private static final String ID = "665f1c2e8a1b2c3d4e5f6a7b";

    private final RecordingMongo mongo = new RecordingMongo(new MutableClock());
    private final ProductRepository repository = mongo.repository();

    @AfterEach
    void close() {
        mongo.close();
    }

    @Test
    void deleteReturnsHowManyWereRemoved() {
        assertThat(repository.deleteProductById(ID)).isEqualTo(1);
        assertThat(mongo.call("deleteMany").document(0)).isEqualTo(new Document("_id", new ObjectId(ID)));

        mongo.matched = 0;
        assertThat(repository.deleteProductById(ID)).isZero();
    }

    /** Sem checar {@code ObjectId.isValid}: a string segue como veio, e nenhum {@code _id} casa. */
    @Test
    void anIdThatIsNotAnObjectIdIsJustNotFound() {
        assertThat(repository.findById("nao-e-objectid")).isEmpty();
        assertThat(mongo.call("find").document(0)).isEqualTo(new Document("_id", "nao-e-objectid"));
    }
}
