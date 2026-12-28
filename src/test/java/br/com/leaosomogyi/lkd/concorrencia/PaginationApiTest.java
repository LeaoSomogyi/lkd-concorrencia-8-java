package br.com.leaosomogyi.lkd.concorrencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.ResultActions;

/**
 * A tabela de paginação do post #7, linha a linha. Aqui quem faz o trabalho é o {@code PageableHandlerMethodArgumentResolver}; no
 * repo .NET os MESMOS casos testam o {@code PageRequestParser}, escrito à mão.
 */
class PaginationApiTest extends AbstractApplicationTest {

    @ParameterizedTest(name = "[{0}] -> page {1}, size {2}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "\"\"                  | 0 | 20",
            "page=&size=           | 0 | 20",
            "page=abc&size=abc     | 0 | 20",
            "page=-1&size=-5       | 0 | 20",
            "size=0                | 0 | 20",
            "page=2&size=10        | 2 | 10",
            "size=100              | 0 | 100",
            "size=101              | 0 | 100",
            "size=500              | 0 | 100",
            "page=99999999999      | 0 | 20",
            "size=99999999999      | 0 | 20",
            "page=1&page=2         | 1 | 20"})
    void pageAndSize(String query, int page, int size) throws Exception {
        Pageable pageable = pageableOf(query);
        assertThat(pageable.getPageNumber()).isEqualTo(page);
        assertThat(pageable.getPageSize()).isEqualTo(size);
    }

    /** O {@code id} no fim é o desempate, acrescentado quando o cliente não o pediu. */
    @ParameterizedTest(name = "[{0}] -> {1}")
    @CsvSource(delimiter = '|', quoteCharacter = '"', value = {
            "\"\"                       | id: ASC",
            "sort=                      | id: ASC",
            "sort=,                     | id: ASC",
            "sort=desc                  | id: ASC",
            "sort=price                 | price: ASC,id: ASC",
            "sort=price,desc            | price: DESC,id: ASC",
            "sort=price,DESC            | price: DESC,id: ASC",
            "sort=price,Asc             | price: ASC,id: ASC",
            "sort=price,name,desc       | price: DESC,name: DESC,id: ASC",
            "sort=price,desc&sort=name  | price: DESC,name: ASC,id: ASC",
            "sort=id,desc               | id: DESC",
            "sort=createdAt&sort=id     | createdAt: ASC,id: ASC",
            "sort=price,desc&sort=      | price: DESC,id: ASC"})
    void sort(String query, String expected) throws Exception {
        assertThat(pageableOf(query).getSort()).hasToString(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"sort=preco", "sort=price,sideways", "sort=_id", "sort=Price", "sort=name&sort=sku",
            "sort=name,asc,ignorecase", "sort=price;desc", "sort=version"})
    void sortOutsideTheWhitelistIs400(String query) throws Exception {
        ResultActions result = mvc.perform(get(URI.create("/api/products?" + query)));

        expectProblem(result, 400, "15.5.1", VALIDATION, "/api/products");
        result.andExpect(jsonPath("$.detail").value("See the 'errors' field for details."))
                .andExpect(jsonPath("$.errors.sort", hasSize(1)))
                .andExpect(jsonPath("$.errors.sort[0]").value("sort must be one of: createdAt, id, name, price, stock"));
        assertThat(REPOSITORY.lastPageable()).isNull(); // nem chegou ao banco
    }

    @Test
    void theEnvelopeHasTheContractFieldsInOrder() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isOk()).andExpect(content().string(
                "{\"content\":[],\"page\":{\"size\":20,\"number\":0,\"totalElements\":0,\"totalPages\":0}}"));
    }

    @Test
    void totalsAndPagesBeyondTheEnd() throws Exception {
        for (int i = 1; i <= 5; i++) {
            createProduct("Produto " + i, "SKU-" + i, "10", i);
        }
        expectPage("size=2&page=0", 2, 2, 0, 3);
        expectPage("size=2&page=2", 1, 2, 2, 3);
        expectPage("size=2&page=9", 0, 2, 9, 3);
        expectPage("size=5", 5, 5, 0, 1);
    }

    @Test
    void pagesFollowTheSort() throws Exception {
        String keyboard = createProduct("Teclado", "KB-001", "199.90", 10);
        String mouse = createProduct("Mouse", "MS-001", "49.90", 0);
        String cable = createProduct("Cabo", "CB-001", "49.90", 3);

        mvc.perform(get("/api/products?sort=price&size=2"))
                .andExpect(jsonPath("$.content[0].id").value(mouse)) // mesmo preço: o id desempata
                .andExpect(jsonPath("$.content[1].id").value(cable));
        mvc.perform(get("/api/products?sort=price&size=2&page=1")).andExpect(jsonPath("$.content[0].id").value(keyboard));
    }

    private void expectPage(String query, int items, int size, int number, int totalPages) throws Exception {
        mvc.perform(get("/api/products?" + query))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(items)))
                .andExpect(jsonPath("$.page.size").value(size))
                .andExpect(jsonPath("$.page.number").value(number))
                .andExpect(jsonPath("$.page.totalElements").value(5))
                .andExpect(jsonPath("$.page.totalPages").value(totalPages));
    }

    /** {@code page=2147483647}: o skip não cabe no int do driver, e o service responde a página vazia sem consultar. */
    @Test
    void aPageTooFarForTheDriverIsEmptyInsteadOfAnError() throws Exception {
        createProduct("KB-001");

        mvc.perform(get("/api/products?page=2147483647&size=100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.page.totalElements").value(1));
        assertThat(REPOSITORY.lastPageable()).isNull();
    }

    private Pageable pageableOf(String query) throws Exception {
        mvc.perform(get(URI.create(query.isEmpty() ? "/api/products" : "/api/products?" + query))).andExpect(status().isOk());
        return REPOSITORY.lastPageable();
    }
}
