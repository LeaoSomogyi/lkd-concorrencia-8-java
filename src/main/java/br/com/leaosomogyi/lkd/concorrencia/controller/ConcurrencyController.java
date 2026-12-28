package br.com.leaosomogyi.lkd.concorrencia.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import br.com.leaosomogyi.lkd.concorrencia.concurrency.SimulatedLatency;
import br.com.leaosomogyi.lkd.concorrencia.dto.CountersResponse;
import br.com.leaosomogyi.lkd.concorrencia.dto.ThreadsResponse;
import br.com.leaosomogyi.lkd.concorrencia.dto.ThreadsResponse.ThreadSnapshot;
import br.com.leaosomogyi.lkd.concorrencia.gateway.SupplierCounters;
import io.swagger.v3.oas.annotations.Operation;

/** Janelas para o que o post explica: em que thread a requisição roda e o que aconteceu com as chamadas a fornecedores. */
@RestController
@RequestMapping("/api/concurrency")
public class ConcurrencyController {

    private static final long LATENCY_MILLIS = 50;

    private final SimulatedLatency latency;
    private final SupplierCounters counters;

    public ConcurrencyController(SimulatedLatency latency, SupplierCounters counters) {
        this.latency = latency;
        this.counters = counters;
    }

    /**
     * A requisição tem UMA thread do começo ao fim, e por isso {@code ThreadLocal}, stack trace e debugger funcionam como sempre.
     * O que pode mudar na espera é o carrier. No .NET async é o contrário: não há thread da requisição, e quem continua depois
     * do {@code await} é qualquer uma livre do pool.
     */
    @GetMapping("/threads")
    @Operation(summary = "A thread da requisição antes e depois de uma espera de 50 ms")
    public ThreadsResponse threads() {
        ThreadSnapshot before = ThreadSnapshot.ofCurrentThread();
        latency.await(LATENCY_MILLIS);
        return ThreadsResponse.of(HealthController.STACK, before, ThreadSnapshot.ofCurrentThread());
    }

    @GetMapping("/counters")
    @Operation(summary = "Chamadas a fornecedores iniciadas, concluídas e canceladas desde o startup")
    public CountersResponse counters() {
        return CountersResponse.from(counters);
    }
}
