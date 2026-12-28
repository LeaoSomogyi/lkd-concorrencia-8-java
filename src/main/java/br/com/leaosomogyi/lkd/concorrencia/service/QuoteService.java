package br.com.leaosomogyi.lkd.concorrencia.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Service;

import br.com.leaosomogyi.lkd.concorrencia.concurrency.SupplierFanOut;
import br.com.leaosomogyi.lkd.concorrencia.domain.Product;
import br.com.leaosomogyi.lkd.concorrencia.domain.ProductNotFoundException;
import br.com.leaosomogyi.lkd.concorrencia.dto.QuoteResponse;
import br.com.leaosomogyi.lkd.concorrencia.dto.QuoteResponse.BestOffer;
import br.com.leaosomogyi.lkd.concorrencia.dto.QuoteResponse.Offer;
import br.com.leaosomogyi.lkd.concorrencia.gateway.Supplier;
import br.com.leaosomogyi.lkd.concorrencia.gateway.SupplierGateway;
import br.com.leaosomogyi.lkd.concorrencia.gateway.SupplierQuote;
import br.com.leaosomogyi.lkd.concorrencia.repository.ProductRepository;

/** Cotação com três fornecedores: todos ao mesmo tempo e com prazo, ou um depois do outro, para comparar. */
@Service
public class QuoteService {

    public static final String PARALLEL = "parallel";
    public static final String SEQUENTIAL = "sequential";

    /** Prazo do conjunto, não de cada fornecedor. */
    static final Duration DEADLINE = Duration.ofMillis(500);

    private static final List<Supplier> SUPPLIERS = List.of(Supplier.values());

    private final ProductRepository repository;
    private final SupplierGateway gateway;
    private final SupplierFanOut fanOut;

    public QuoteService(ProductRepository repository, SupplierGateway gateway, SupplierFanOut fanOut) {
        this.repository = repository;
        this.gateway = gateway;
        this.fanOut = fanOut;
    }

    /**
     * @param mode {@link #PARALLEL} ou {@link #SEQUENTIAL}, já validado pelo controller
     * @throws ProductNotFoundException se o produto não existe
     */
    public QuoteResponse quote(String id, String mode, boolean slow) {
        Product product = repository.findById(id).orElseThrow(() -> ProductNotFoundException.byId(id));
        BigDecimal price = product.getPrice();

        long start = System.nanoTime(); // relógio monotônico: o do sistema pode ser ajustado no meio da medição
        List<Offer> offers = SEQUENTIAL.equals(mode) ? oneByOne(price, slow) : allAtOnce(price, slow);
        long elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

        // Resposta parcial é decisão de negócio: duas ofertas agora valem mais do que três daqui a três segundos.
        boolean complete = offers.stream().allMatch(Offer::answered);
        return new QuoteResponse(product.getId(), mode, complete, elapsedMillis, best(offers), offers);
    }

    private List<Offer> allAtOnce(BigDecimal price, boolean slow) {
        List<Callable<SupplierQuote>> tasks = SUPPLIERS.stream()
                .<Callable<SupplierQuote>>map(supplier -> () -> gateway.quote(supplier, price, slow))
                .toList();
        List<Optional<SupplierQuote>> quotes = fanOut.callAll(tasks, DEADLINE);

        List<Offer> offers = new ArrayList<>(quotes.size());
        for (int i = 0; i < quotes.size(); i++) {
            Supplier supplier = SUPPLIERS.get(i);
            offers.add(quotes.get(i).map(quote -> Offer.ok(supplier, quote)).orElseGet(() -> Offer.timeout(supplier)));
        }
        return offers;
    }

    /** Na própria thread da requisição e sem prazo: é só a régua para medir o ganho do paralelo. */
    private List<Offer> oneByOne(BigDecimal price, boolean slow) {
        return SUPPLIERS.stream().map(supplier -> Offer.ok(supplier, gateway.quote(supplier, price, slow))).toList();
    }

    /** Empate fica com o primeiro da lista. */
    private static BestOffer best(List<Offer> offers) {
        return offers.stream().filter(Offer::answered).min(Comparator.comparing(Offer::price))
                .map(offer -> new BestOffer(offer.supplier(), offer.price()))
                .orElse(null);
    }
}
