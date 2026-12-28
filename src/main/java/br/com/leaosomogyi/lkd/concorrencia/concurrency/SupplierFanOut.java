package br.com.leaosomogyi.lkd.concorrencia.concurrency;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/**
 * Várias chamadas ao mesmo tempo, com prazo para o conjunto. No .NET: {@code Task.WhenAll} e
 * {@code CancellationTokenSource.CancelAfter}.
 * <p>
 * Uma virtual thread por tarefa, sem pool: elas são baratas, e guardar para reusar só criaria um limite sem querer. Isso vale
 * mesmo com {@code APP_VIRTUAL_THREADS=false}, que só troca as threads do Tomcat.
 * <p>
 * PEGADINHA: o executor fica escondido aqui dentro de propósito. Se ele fosse um {@code @Bean}, o {@code applicationTaskExecutor} do
 * Boot, que é {@code @ConditionalOnMissingBean(Executor.class)}, sumiria sem nenhum aviso (veja o
 * {@code ApplicationTaskExecutorTest}).
 */
@Component
public class SupplierFanOut {

    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    /**
     * Roda todas as tarefas e espera por elas, no máximo por {@code deadline}. As que não terminaram são interrompidas.
     *
     * @return um resultado por tarefa, na ordem recebida; vazio para a que estourou o prazo
     */
    public <T> List<Optional<T>> callAll(List<Callable<T>> tasks, Duration deadline) {
        List<Callable<T>> withContext = tasks.stream().map(MdcPropagation::wrap).toList();
        List<Future<T>> futures;
        try {
            // Devolve os Future na ordem das tarefas, todos concluídos: quem passou do prazo já volta cancelado.
            futures = executor.invokeAll(withContext, deadline.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException ex) {
            throw WaitInterruptedException.restoringTheFlag(ex);
        }

        List<Optional<T>> results = new ArrayList<>(futures.size());
        for (Future<T> future : futures) {
            results.add(switch (future.state()) {
                case SUCCESS -> Optional.of(future.resultNow());
                case CANCELLED -> Optional.empty();
                case FAILED -> throw unchecked(future.exceptionNow());
                case RUNNING -> throw new IllegalStateException("invokeAll returned a running task");
            });
        }
        return results;
    }

    /** Uma falha de verdade não vira TIMEOUT: sobe como veio e termina no 500. */
    private static RuntimeException unchecked(Throwable cause) {
        if (cause instanceof Error error) {
            throw error;
        }
        return cause instanceof RuntimeException runtime ? runtime : new IllegalStateException(cause);
    }

    /** Espera as tarefas em andamento. */
    @PreDestroy
    void close() {
        executor.close();
    }
}
