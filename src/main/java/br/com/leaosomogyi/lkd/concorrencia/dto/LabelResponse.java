package br.com.leaosomogyi.lkd.concorrencia.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** {@code POST /api/products/{id}/labels}. */
public record LabelResponse(
        @Schema(example = "665f1c2e8a1b2c3d4e5f6a7b") String productId,
        @Schema(example = "KB-001") String sku,
        @Schema(example = "2", description = "Impressões em curso quando esta começou, contando com ela: nunca passa de 2") int concurrent,
        @Schema(example = "201", description = "Quanto esperou pela vez") long waitedMs) {
}
