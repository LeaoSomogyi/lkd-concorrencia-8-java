package br.com.leaosomogyi.lkd.concorrencia.repository;

import java.util.Optional;

import br.com.leaosomogyi.lkd.concorrencia.domain.Product;

/**
 * Fragmento do {@link ProductRepository} para o único caso que o {@code save()} não cobre: documentos dos posts #1 a #6, que
 * não têm o campo {@code version}. O Spring Data acha a implementação pelo sufixo {@code Impl} (post #7).
 */
public interface UnversionedProductRepository {

    /**
     * Primeira gravação de um documento sem o campo {@code version}.
     *
     * @return o produto já com {@code version: 1}; vazio se ele não existe mais ou se alguém gravou antes
     */
    Optional<Product> updateUnversioned(Product product);
}
