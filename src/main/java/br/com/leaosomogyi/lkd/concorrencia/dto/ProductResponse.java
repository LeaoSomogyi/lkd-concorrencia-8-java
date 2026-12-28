package br.com.leaosomogyi.lkd.concorrencia.dto;

import java.math.BigDecimal;
import java.time.Instant;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Representação JSON de um produto:
 * {@code { "id", "name", "sku", "price", "stock", "createdAt", "updatedAt", "version" }}.
 */
public record ProductResponse(
        @Schema(example = "665f1c2e8a1b2c3d4e5f6a7b") String id,
        @Schema(example = "Teclado") String name,
        @Schema(example = "KB-001") String sku,
        @Schema(example = "199.90") BigDecimal price,
        @Schema(example = "10") int stock,
        Instant createdAt,
        Instant updatedAt,
        @Schema(example = "0", description = "Devolva este valor no PUT") long version) {

    public static ProductResponse from(Product product) {
        return new ProductResponse(product.getId(), product.getName(), product.getSku(), product.getPrice(),
                product.getStock(), product.getCreatedAt(), product.getUpdatedAt(),
                // Documento gravado antes do post #7 não tem version. Para o cliente, isso é a versão 0.
                product.getVersion() == null ? 0 : product.getVersion());
    }
}
