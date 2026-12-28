package br.com.leaosomogyi.lkd.concorrencia.gateway;

import java.math.BigDecimal;

/**
 * O que um fornecedor respondeu.
 *
 * @param correlationId o id que o {@link SupplierGateway} encontrou no MDC da thread em que rodou
 */
public record SupplierQuote(BigDecimal price, String correlationId) {
}
