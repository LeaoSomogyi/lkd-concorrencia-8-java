package br.com.leaosomogyi.lkd.concorrencia.gateway;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import br.com.leaosomogyi.lkd.concorrencia.concurrency.SimulatedLatency;
import br.com.leaosomogyi.lkd.concorrencia.concurrency.WaitInterruptedException;
import br.com.leaosomogyi.lkd.concorrencia.web.CorrelationIdFilter;

/**
 * A consulta a UM fornecedor, simulada com uma espera (cliente HTTP de verdade, com retry, é assunto do post #16).
 * <p>
 * O correlation id não vem por parâmetro de propósito: sai do {@link MDC}, como o {@code %X{correlationId}} do log. Se ele
 * aparece na resposta, o contexto chegou à thread da tarefa.
 */
@Component
public class SupplierGateway {

    private static final Logger log = LoggerFactory.getLogger(SupplierGateway.class);

    private final SimulatedLatency latency;
    private final SupplierCounters counters;

    public SupplierGateway(SimulatedLatency latency, SupplierCounters counters) {
        this.latency = latency;
        this.counters = counters;
    }

    /** @throws WaitInterruptedException se a consulta for cancelada no meio */
    public SupplierQuote quote(Supplier supplier, BigDecimal catalogPrice, boolean slow) {
        counters.onStart();
        log.debug("Quoting supplier {}", supplier.id());
        try {
            latency.await(supplier.latencyMillis(slow));
        } catch (WaitInterruptedException ex) {
            counters.onCancel();
            log.debug("Supplier {} cancelled", supplier.id());
            throw ex;
        }
        counters.onComplete();
        BigDecimal price = catalogPrice.multiply(supplier.factor()).setScale(2, RoundingMode.HALF_EVEN);
        return new SupplierQuote(price, MDC.get(CorrelationIdFilter.MDC_KEY));
    }
}
