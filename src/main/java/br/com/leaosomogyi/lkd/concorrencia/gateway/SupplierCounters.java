package br.com.leaosomogyi.lkd.concorrencia.gateway;

import java.util.concurrent.atomic.AtomicLong;

import org.springframework.stereotype.Component;

/**
 * Quantas chamadas a fornecedores começaram, terminaram e foram canceladas desde o startup. É o que mostra se o trabalho parou
 * quando ninguém mais queria a resposta. (Métricas de verdade são assunto do post #13.)
 */
@Component
public class SupplierCounters {

    private final AtomicLong started = new AtomicLong();
    private final AtomicLong completed = new AtomicLong();
    private final AtomicLong cancelled = new AtomicLong();

    void onStart() {
        started.incrementAndGet();
    }

    void onComplete() {
        completed.incrementAndGet();
    }

    void onCancel() {
        cancelled.incrementAndGet();
    }

    public long started() {
        return started.get();
    }

    public long completed() {
        return completed.get();
    }

    public long cancelled() {
        return cancelled.get();
    }
}
