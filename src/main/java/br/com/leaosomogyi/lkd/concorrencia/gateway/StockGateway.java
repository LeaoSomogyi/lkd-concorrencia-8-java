package br.com.leaosomogyi.lkd.concorrencia.gateway;

import org.springframework.stereotype.Component;

import br.com.leaosomogyi.lkd.concorrencia.concurrency.SimulatedLatency;
import br.com.leaosomogyi.lkd.concorrencia.domain.Product;

/** O "serviço de estoque": demora 200 ms e responde o que já estava no produto. Só a espera interessa. */
@Component
public class StockGateway {

    private static final long LATENCY_MILLIS = 200;

    private final SimulatedLatency latency;

    public StockGateway(SimulatedLatency latency) {
        this.latency = latency;
    }

    public int currentStock(Product product) {
        latency.await(LATENCY_MILLIS);
        return product.getStock();
    }
}
