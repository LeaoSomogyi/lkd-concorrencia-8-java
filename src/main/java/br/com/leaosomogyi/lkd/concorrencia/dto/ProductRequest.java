package br.com.leaosomogyi.lkd.concorrencia.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Corpo do POST em /api/products. Regras e mensagens são as do post #6, que explica cada anotação; o PUT tem as mesmas, mais
 * a {@code version} ({@link ProductUpdateRequest}).
 */
public record ProductRequest(

        @Schema(example = "Teclado")
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must have at most 100 characters")
        String name,

        @Schema(example = "KB-001")
        @NotBlank(message = "sku is required")
        // O "^$|" aceita a string vazia, para "" dar só "sku is required" (o @Pattern só ignora null).
        @Pattern(regexp = "^$|^[A-Z0-9-]{3,20}$", message = "sku must be 3 to 20 characters: A-Z, 0-9 or '-'")
        String sku,

        @Schema(example = "199.90")
        @NotNull(message = "price is required")
        @DecimalMin(value = "0", inclusive = false, message = "price must be greater than 0")
        // Zeros à direita (199.900) passam por causa do BigDecimalDigitsValidator.
        @Digits(integer = 6, fraction = 2, message = "price must have at most 6 integer digits and 2 decimals")
        BigDecimal price,

        @Schema(example = "10")
        @NotNull(message = "stock is required")
        @Min(value = 0, message = "stock must be between 0 and 100000")
        @Max(value = 100000, message = "stock must be between 0 and 100000")
        Integer stock) {
}
