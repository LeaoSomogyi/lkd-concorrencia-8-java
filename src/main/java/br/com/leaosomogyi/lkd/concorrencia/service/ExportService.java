package br.com.leaosomogyi.lkd.concorrencia.service;

import org.springframework.stereotype.Service;

import br.com.leaosomogyi.lkd.concorrencia.concurrency.SimulatedLatency;
import br.com.leaosomogyi.lkd.concorrencia.dto.ExportResponse;
import br.com.leaosomogyi.lkd.concorrencia.repository.ProductRepository;

/** O relatório pesado de mentira. Quem limita quantos rodam é o {@code ExportLimitInterceptor}, antes de chegar aqui. */
@Service
public class ExportService {

    private static final long LATENCY_MILLIS = 1000;

    private final ProductRepository repository;
    private final SimulatedLatency latency;

    public ExportService(ProductRepository repository, SimulatedLatency latency) {
        this.repository = repository;
        this.latency = latency;
    }

    public ExportResponse export() {
        long total = repository.count();
        latency.await(LATENCY_MILLIS);
        return new ExportResponse(total);
    }
}
