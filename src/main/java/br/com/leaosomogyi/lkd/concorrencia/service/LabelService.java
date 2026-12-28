package br.com.leaosomogyi.lkd.concorrencia.service;

import org.springframework.stereotype.Service;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;
import br.com.leaosomogyi.lkd.concorrencia.domain.ProductNotFoundException;
import br.com.leaosomogyi.lkd.concorrencia.dto.LabelResponse;
import br.com.leaosomogyi.lkd.concorrencia.gateway.LabelPrinter;
import br.com.leaosomogyi.lkd.concorrencia.gateway.PrintedLabel;
import br.com.leaosomogyi.lkd.concorrencia.repository.ProductRepository;

/**
 * Pede a etiqueta e espera a vez. O limite mora no {@link LabelPrinter}, que é OUTRO bean: a chamada passa pelo proxy, e só
 * por isso o {@code @ConcurrencyLimit} age.
 */
@Service
public class LabelService {

    private final ProductRepository repository;
    private final LabelPrinter printer;

    public LabelService(ProductRepository repository, LabelPrinter printer) {
        this.repository = repository;
        this.printer = printer;
    }

    /** @throws ProductNotFoundException se o produto não existe (nem entra na espera) */
    public LabelResponse print(String id) {
        Product product = repository.findById(id).orElseThrow(() -> ProductNotFoundException.byId(id));
        PrintedLabel label = printer.print(System.nanoTime());
        return new LabelResponse(product.getId(), product.getSku(), label.concurrent(), label.waitedMillis());
    }
}
