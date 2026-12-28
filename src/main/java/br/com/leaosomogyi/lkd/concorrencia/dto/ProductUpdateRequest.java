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
 * Corpo do PUT: os campos do {@link ProductRequest}, com as mesmas regras, mais a {@code version} que o cliente leu. É ela
 * que permite responder 409 em vez de sobrescrever a alteração de outra pessoa.
 * <p>
 * As anotações se repetem porque records não herdam. Uma alternativa seria um {@code @JsonUnwrapped} ou uma constraint
 * composta; para quatro campos, repetir é mais fácil de ler.
 */
public record ProductUpdateRequest(

        @Schema(example = "Teclado")
        @NotBlank(message = "name is required")
        @Size(max = 100, message = "name must have at most 100 characters")
        String name,

        @Schema(example = "KB-001")
        @NotBlank(message = "sku is required")
        @Pattern(regexp = "^$|^[A-Z0-9-]{3,20}$", message = "sku must be 3 to 20 characters: A-Z, 0-9 or '-'")
        String sku,

        @Schema(example = "199.90")
        @NotNull(message = "price is required")
        @DecimalMin(value = "0", inclusive = false, message = "price must be greater than 0")
        @Digits(integer = 6, fraction = 2, message = "price must have at most 6 integer digits and 2 decimals")
        BigDecimal price,

        @Schema(example = "10")
        @NotNull(message = "stock is required")
        @Min(value = 0, message = "stock must be between 0 and 100000")
        @Max(value = 100000, message = "stock must be between 0 and 100000")
        Integer stock,

        @Schema(example = "0", description = "A version devolvida pelo último GET, POST ou PUT")
        @NotNull(message = "version is required")
        @Min(value = 0, message = "version must be greater than or equal to 0")
        Long version) {
}
