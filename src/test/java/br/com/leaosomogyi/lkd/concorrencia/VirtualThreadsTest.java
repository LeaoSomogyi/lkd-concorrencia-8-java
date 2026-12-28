package br.com.leaosomogyi.lkd.concorrencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.http.HttpTimeoutException;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** Peças 1 e 2 no modo padrão do repo, com {@code spring.threads.virtual.enabled=true} vindo do {@code application.yml}. */
@TestPropertySource(properties = {AbstractTomcatTest.TWO_THREADS, AbstractTomcatTest.TWO_SPARE_THREADS})
class VirtualThreadsTest extends AbstractTomcatTest {

    /** A espera desmonta a virtual thread do carrier, mas quem volta é ela mesma. O carrier, não: esse pode mudar. */
    @Test
    void theRequestKeepsTheSameVirtualThreadAcrossTheWait() throws Exception {
        assertThat(this.<String>read("/api/concurrency/threads", "$.mode")).isEqualTo("virtual");
        assertThat(this.<Boolean>read("/api/concurrency/threads", "$.before.virtual")).isTrue();
        assertThat(this.<Boolean>read("/api/concurrency/threads", "$.after.virtual")).isTrue();
        assertThat(this.<Boolean>read("/api/concurrency/threads", "$.sameThread")).isTrue();
        assertThat(this.<String>read("/api/concurrency/threads", "$.before.carrier")).startsWith("ForkJoinPool-");
        assertThat(this.<String>read("/api/concurrency/threads", "$.after.carrier")).startsWith("ForkJoinPool-");
    }

    /** O {@code server.tomcat.threads.max=2} está lá, mas não vale nada: com virtual threads não há pool. */
    @Test
    void sixWaitsTakeAsLongAsOne() throws Exception {
        assertThat(millisForSixAvailabilities()).isBetween(190L, 550L);
    }

    /**
     * O Spring MVC não avisa que o cliente foi embora: os três fornecedores são consultados até o fim, para ninguém. No .NET, o
     * {@code CancellationToken} da action para no meio. É por isso que o modo paralelo tem prazo.
     */
    @Test
    void theWorkGoesOnAfterTheClientGivesUp() throws Exception {
        String path = "/api/products/" + insertProduct() + "/quote?mode=sequential&slow=true";
        int started = counter("started");
        int completed = counter("completed");
        int cancelled = counter("cancelled");

        assertThatThrownBy(() -> get(path, Duration.ofSeconds(1))).isInstanceOf(HttpTimeoutException.class);

        for (int i = 0; i < 100 && counter("completed") < completed + 3; i++) {
            Thread.sleep(100);
        }
        assertThat(counter("started")).isEqualTo(started + 3);
        assertThat(counter("completed")).isEqualTo(completed + 3);
        assertThat(counter("cancelled")).isEqualTo(cancelled);
    }

    private int counter(String name) throws Exception {
        return read("/api/concurrency/counters", "$." + name);
    }
}
