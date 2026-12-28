package br.com.leaosomogyi.lkd.concorrencia.service;

import java.util.Set;
import java.util.TreeSet;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import br.com.leaosomogyi.lkd.concorrencia.domain.InvalidSortException;
import br.com.leaosomogyi.lkd.concorrencia.domain.Product;

/**
 * O pedaço da paginação que o Spring NÃO entrega. O {@code Pageable} chega pronto da query string, mas com qualquer nome de
 * campo no {@code sort}: sem uma lista branca, {@code sort=preco} ordenaria por um campo que não existe, em silêncio.
 */
final class SortWhitelist {

    private static final String ID = "id";
    private static final Set<String> ALLOWED = new TreeSet<>(Set.of(ID, "name", "price", "stock", "createdAt"));
    private static final String MESSAGE = "sort must be one of: " + String.join(", ", ALLOWED);

    private SortWhitelist() {
    }

    /**
     * Confere os campos e acrescenta o {@code id} como desempate. Sem ele, produtos de mesmo preço não têm ordem definida
     * entre uma consulta e outra, e um item pode aparecer em duas páginas ou em nenhuma.
     *
     * @throws InvalidSortException (400) se houver campo fora da lista
     */
    static Pageable apply(Pageable pageable) {
        Sort sort = pageable.getSort();
        for (Sort.Order order : sort) {
            // O resolver aceita um terceiro elemento, "sort=name,asc,ignorecase", que o Spring Data MongoDB recusa com
            // IllegalArgumentException (500). Para o contrato, "ignorecase" é só mais um campo desconhecido.
            if (!ALLOWED.contains(order.getProperty()) || order.isIgnoreCase()) {
                throw new InvalidSortException(MESSAGE);
            }
        }
        if (sort.getOrderFor(ID) == null) {
            sort = sort.and(Sort.by(Product::getId)); // o mapeamento troca "id" por "_id"
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort);
    }
}
