package br.com.leaosomogyi.lkd.concorrencia.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** {@code GET /api/products/export}. */
public record ExportResponse(@Schema(example = "42") long totalProducts) {
}
