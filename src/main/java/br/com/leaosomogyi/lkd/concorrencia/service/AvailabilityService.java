package br.com.leaosomogyi.lkd.concorrencia.service;

import org.springframework.stereotype.Service;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;
import br.com.leaosomogyi.lkd.concorrencia.domain.ProductNotFoundException;
import br.com.leaosomogyi.lkd.concorrencia.dto.AvailabilityResponse;
import br.com.leaosomogyi.lkd.concorrencia.gateway.StockGateway;
import br.com.leaosomogyi.lkd.concorrencia.repository.ProductRepository;

/**
 * Duas esperas em sequência, o Mongo e o serviço de estoque, em código bloqueante comum. Nada aqui (nem no driver, que é o
 * síncrono) precisou mudar para rodar em virtual threads. No .NET, cada linha destas tem um {@code await}.
 */
@Service
public class AvailabilityService {

    private final ProductRepository repository;
    private final StockGateway stock;

    public AvailabilityService(ProductRepository repository, StockGateway stock) {
        this.repository = repository;
        this.stock = stock;
    }

    /** @throws ProductNotFoundException se o produto não existe */
    public AvailabilityResponse check(String id) {
        Product product = repository.findById(id).orElseThrow(() -> ProductNotFoundException.byId(id));
        int available = stock.currentStock(product);
        return new AvailabilityResponse(product.getId(), available > 0, available);
    }
}
