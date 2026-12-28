package br.com.leaosomogyi.lkd.concorrencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.test.web.servlet.ResultActions;

import br.com.leaosomogyi.lkd.concorrencia.support.Burst;

/** Peça 7: 2 rodando, 2 na fila, o resto recebe 503 na hora. O {@code @Timeout} pega vaga perdida, que viraria espera eterna. */
@Timeout(60)
class ExportApiTest extends AbstractApplicationTest {

    /** Também prova que a rota literal vence o {@code /{id}}: "export" não é um produto. */
    @Test
    void countsTheProducts() throws Exception {
        createProduct("KB-001");
        createProduct("KB-002");

        mvc.perform(get("/api/products/export"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"totalProducts\":2}"));
    }

    @Test
    void sixAtOnceAreFourOkAndTwo503() throws Exception {
        expectFourOkAndTwo503();
        expectFourOkAndTwo503(); // e as vagas voltaram
    }

    /** O {@code postHandle} não roda quando o controller lança exceção; o {@code afterCompletion} roda. */
    @Test
    void theSlotComesBackAfterAnException() throws Exception {
        for (int i = 0; i < 3; i++) { // uma a mais do que as vagas
            REPOSITORY.failNextCount(new IllegalStateException("falha proposital"));
            mvc.perform(get("/api/products/export")).andExpect(status().isInternalServerError());
        }
        expectFourOkAndTwo503();
    }

    /** {@code PUT /api/products/{id}} com id "export" tem o mesmo caminho, mas não é exportação. */
    @Test
    void otherMethodsOnTheSamePathAreNotLimited() throws Exception {
        expectProblem(putProduct("export", productWithVersion("KB-001", 0)), 404, "15.5.5", "Product not found",
                "/api/products/export");
    }

    private void expectFourOkAndTwo503() throws Exception {
        List<ResultActions> results = Burst.of(6, () -> mvc.perform(get("/api/products/export")));

        assertThat(results.stream().map(result -> result.andReturn().getResponse().getStatus()).toList())
                .containsExactlyInAnyOrder(200, 200, 200, 200, 503, 503);
        for (ResultActions result : results) {
            if (result.andReturn().getResponse().getStatus() == 503) {
                expectProblem(result, 503, "15.6.4", "Too many concurrent requests", "/api/products/export");
                result.andExpect(header().string("Retry-After", "1"))
                        .andExpect(jsonPath("$.detail").value("The export is busy. Try again in a moment."));
            }
        }
    }
}
