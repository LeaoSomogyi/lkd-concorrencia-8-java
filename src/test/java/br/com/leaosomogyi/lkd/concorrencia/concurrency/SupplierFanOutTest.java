package br.com.leaosomogyi.lkd.concorrencia.concurrency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class SupplierFanOutTest {

    private final SupplierFanOut fanOut = new SupplierFanOut();

    @AfterEach
    void close() {
        fanOut.close();
    }

    @Test
    void resultsComeInTheOrderOfTheTasksAndNotOfTheirEnd() {
        List<Callable<String>> tasks = List.of(() -> after(150, "lenta"), () -> after(1, "rápida"));

        assertThat(fanOut.callAll(tasks, Duration.ofSeconds(5))).containsExactly(Optional.of("lenta"), Optional.of("rápida"));
    }

    @Test
    void tasksRunOnVirtualThreads() {
        List<Callable<Boolean>> tasks = List.of(() -> Thread.currentThread().isVirtual());

        assertThat(fanOut.callAll(tasks, Duration.ofSeconds(5))).containsExactly(Optional.of(true));
    }

    /** O prazo não só devolve vazio: INTERROMPE a tarefa, que assim para de gastar recurso à toa. */
    @Test
    void theLateTaskIsInterrupted() throws Exception {
        CountDownLatch interrupted = new CountDownLatch(1);
        List<Callable<String>> tasks = List.of(() -> "ok", () -> {
            try {
                Thread.sleep(10_000);
                return "tarde demais";
            } catch (InterruptedException ex) {
                interrupted.countDown();
                throw ex;
            }
        });

        assertThat(fanOut.callAll(tasks, Duration.ofMillis(200))).containsExactly(Optional.of("ok"), Optional.empty());
        assertThat(interrupted.await(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void aRealFailureIsNotATimeout() {
        List<Callable<String>> tasks = List.of(() -> "ok", () -> {
            throw new IllegalArgumentException("falha proposital");
        });

        assertThatThrownBy(() -> fanOut.callAll(tasks, Duration.ofSeconds(5)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("falha proposital");
    }

    /** Capturar {@code InterruptedException} apaga a marca; quem está acima na pilha precisa dela de volta. */
    @Test
    void theInterruptedFlagIsRestored() {
        Thread.currentThread().interrupt();
        assertThatThrownBy(() -> new SimulatedLatency().await(1_000)).isInstanceOf(WaitInterruptedException.class);
        assertThat(Thread.interrupted()).isTrue(); // interrupted() lê E limpa, para não atrapalhar o próximo teste
    }

    private static String after(long millis, String value) throws InterruptedException {
        Thread.sleep(millis);
        return value;
    }
}
