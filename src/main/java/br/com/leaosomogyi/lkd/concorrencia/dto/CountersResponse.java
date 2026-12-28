package br.com.leaosomogyi.lkd.concorrencia.dto;

import br.com.leaosomogyi.lkd.concorrencia.gateway.SupplierCounters;
import io.swagger.v3.oas.annotations.media.Schema;

/** {@code GET /api/concurrency/counters}: chamadas a fornecedores desde o startup. */
public record CountersResponse(
        @Schema(example = "12") long started,
        @Schema(example = "11") long completed,
        @Schema(example = "1", description = "A espera foi interrompida") long cancelled) {

    public static CountersResponse from(SupplierCounters counters) {
        return new CountersResponse(counters.started(), counters.completed(), counters.cancelled());
    }
}
