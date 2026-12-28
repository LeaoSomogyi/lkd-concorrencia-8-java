package br.com.leaosomogyi.lkd.concorrencia.dto;

import java.math.BigDecimal;
import java.util.List;

import br.com.leaosomogyi.lkd.concorrencia.gateway.Supplier;
import br.com.leaosomogyi.lkd.concorrencia.gateway.SupplierQuote;
import io.swagger.v3.oas.annotations.media.Schema;

/** {@code GET /api/products/{id}/quote}. */
public record QuoteResponse(
        @Schema(example = "665f1c2e8a1b2c3d4e5f6a7b") String productId,
        @Schema(example = "parallel") String mode,
        @Schema(description = "false se algum fornecedor passou do prazo") boolean complete,
        @Schema(example = "203", description = "Só a consulta aos fornecedores, sem a busca do produto") long elapsedMs,
        @Schema(description = "A menor entre as OK; null se nenhuma respondeu a tempo") BestOffer bestOffer,
        @Schema(description = "Sempre na ordem alfa, beta, gama") List<Offer> offers) {

    public record BestOffer(
            @Schema(example = "gama") String supplier,
            @Schema(example = "185.91") BigDecimal price) {
    }

    public record Offer(
            @Schema(example = "alfa") String supplier,
            @Schema(allowableValues = {OK, TIMEOUT}) String status,
            @Schema(example = "199.90", description = "null no TIMEOUT") BigDecimal price,
            @Schema(description = "O id que o fornecedor viu na thread dele; null no TIMEOUT") String correlationId) {

        public static final String OK = "OK";
        public static final String TIMEOUT = "TIMEOUT";

        public static Offer ok(Supplier supplier, SupplierQuote quote) {
            return new Offer(supplier.id(), OK, quote.price(), quote.correlationId());
        }

        public static Offer timeout(Supplier supplier) {
            return new Offer(supplier.id(), TIMEOUT, null, null);
        }

        /** Não se chama {@code isAnswered} de propósito: o Jackson publicaria um campo a mais no JSON. */
        public boolean answered() {
            return OK.equals(status);
        }
    }
}
