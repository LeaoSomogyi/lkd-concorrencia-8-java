package br.com.leaosomogyi.lkd.concorrencia.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** {@code GET /api/products/{id}/availability}. */
public record AvailabilityResponse(
        @Schema(example = "665f1c2e8a1b2c3d4e5f6a7b") String productId,
        @Schema(example = "true", description = "stock > 0") boolean available,
        @Schema(example = "10") int stock) {
}
