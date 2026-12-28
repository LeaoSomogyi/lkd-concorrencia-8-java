package br.com.leaosomogyi.lkd.concorrencia.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

/** Peça 4. No .NET o teste irmão prova o contrário: o {@code AsyncLocal} chega sozinho. */
class MdcDoesNotFollowVirtualThreadsTest {

    private static final Callable<String> READ = () -> MDC.get("correlationId");

    @BeforeEach
    void fillTheMdc() {
        MDC.put("correlationId", "abc");
    }

    @AfterEach
    void clearTheMdc() {
        MDC.clear();
    }

    @Test
    void withoutTheWrapTheMdcArrivesEmpty() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            assertThat(executor.submit(READ).get()).isNull();
        }
    }

    @Test
    void withTheWrapItArrives() throws Exception {
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            assertThat(executor.submit(MdcPropagation.wrap(READ)).get()).isEqualTo("abc");
        }
    }

    /** Um pool de UMA thread, para a segunda tarefa cair na mesma: é onde o vazamento apareceria. */
    @Test
    void itDoesNotLeakToTheNextTaskOfTheThread() throws Exception {
        try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
            assertThat(executor.submit(MdcPropagation.wrap(READ)).get()).isEqualTo("abc");
            assertThat(executor.submit(READ).get()).isNull();
        }
        assertThat(MDC.get("correlationId")).isEqualTo("abc"); // e quem chamou continua com o seu
    }

    @Test
    void anEmptyMdcIsNotAProblem() throws Exception {
        MDC.clear();

        assertThat(MdcPropagation.wrap(READ).call()).isNull();
    }
}
