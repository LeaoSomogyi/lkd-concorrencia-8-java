package br.com.leaosomogyi.lkd.concorrencia;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** O "modo errado" ({@code APP_VIRTUAL_THREADS=false}), que é o PADRÃO do Boot: cada espera prende uma thread do Tomcat. */
@TestPropertySource(properties = {"APP_VIRTUAL_THREADS=false", AbstractTomcatTest.TWO_THREADS,
        AbstractTomcatTest.TWO_SPARE_THREADS})
class PlatformThreadsTest extends AbstractTomcatTest {

    @Test
    void theRequestRunsOnAPlatformThread() throws Exception {
        assertThat(this.<String>read("/api/concurrency/threads", "$.mode")).isEqualTo("platform");
        assertThat(this.<Boolean>read("/api/concurrency/threads", "$.before.virtual")).isFalse();
        assertThat(this.<Object>read("/api/concurrency/threads", "$.before.carrier")).isNull();
        assertThat(this.<Boolean>read("/api/concurrency/threads", "$.sameThread")).isTrue();
    }

    /** Seis esperas de 200 ms em duas threads: três rodadas. Com 200 threads, a mesma conta dá o teto de 1.000 req/s. */
    @Test
    void sixWaitsQueueUpForTwoThreads() throws Exception {
        assertThat(millisForSixAvailabilities()).isGreaterThanOrEqualTo(580);
    }

    /** O fan-out tem as próprias virtual threads: continua paralelo. */
    @Test
    void theFanOutDoesNotDependOnTheMode() throws Exception {
        String path = "/api/products/" + insertProduct() + "/quote";
        read(path, "$.mode"); // aquece

        assertThat(this.<Integer>read(path, "$.elapsedMs")).isLessThan(440);
    }
}
