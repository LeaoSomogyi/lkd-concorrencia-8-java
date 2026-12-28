package br.com.leaosomogyi.lkd.concorrencia.gateway;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.resilience.annotation.ConcurrencyLimit;
import org.springframework.stereotype.Component;

import br.com.leaosomogyi.lkd.concorrencia.concurrency.SimulatedLatency;

/**
 * A impressora de etiquetas, que só aguenta duas impressões por vez. Quem chega depois ESPERA, sem erro.
 * <p>
 * O limite inteiro é a anotação {@link ConcurrencyLimit}. No .NET: um {@code SemaphoreSlim(2, 2)} com {@code WaitAsync},
 * {@code try}, {@code finally} e {@code Release}.
 * <p>
 * PEGADINHAS:
 * <ul>
 *   <li>Sem {@code @EnableResilientMethods} (em {@code ResilienceConfig}) a anotação não faz nada, em silêncio.</li>
 *   <li>Quem limita é o proxy: uma chamada de dentro desta classe ({@code this.print(...)}) passaria direto.</li>
 *   <li>O limite é desta instância do app. Com três réplicas, são seis impressões ao mesmo tempo.</li>
 * </ul>
 */
@Component
public class LabelPrinter {

    private static final long LATENCY_MILLIS = 200;

    private final SimulatedLatency latency;
    private final AtomicInteger running = new AtomicInteger();

    public LabelPrinter(SimulatedLatency latency) {
        this.latency = latency;
    }

    /**
     * @param arrivedAtNanos {@link System#nanoTime()} de quem chama. Tem de vir de fora: quando este método começa, a espera
     *                       pela vez já passou (ela acontece no proxy)
     */
    @ConcurrencyLimit(2)
    public PrintedLabel print(long arrivedAtNanos) {
        long waitedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - arrivedAtNanos);
        int concurrent = running.incrementAndGet();
        try {
            latency.await(LATENCY_MILLIS);
            return new PrintedLabel(concurrent, waitedMillis);
        } finally {
            running.decrementAndGet();
        }
    }
}
