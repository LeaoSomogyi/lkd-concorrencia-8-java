package br.com.leaosomogyi.lkd.concorrencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import com.jayway.jsonpath.JsonPath;

import br.com.leaosomogyi.lkd.concorrencia.support.Burst;

/** Peça 6: no máximo 2 por vez, e o resto espera, sem erro. */
class LabelsApiTest extends AbstractApplicationTest {

    @Test
    void sixAtOnceAreAllServedTwoAtATime() throws Exception {
        String id = createProduct("KB-001");

        List<MockHttpServletResponse> responses = Burst.of(6, () -> mvc.perform(
                post("/api/products/{id}/labels", id).header("X-Api-Key", KEY)).andReturn().getResponse());

        int maxConcurrent = 0;
        int maxWaited = 0;
        for (MockHttpServletResponse response : responses) {
            assertThat(response.getStatus()).isEqualTo(200);
            int concurrent = JsonPath.read(response.getContentAsString(), "$.concurrent");
            int waited = JsonPath.read(response.getContentAsString(), "$.waitedMs");
            assertThat(concurrent).isBetween(1, 2);
            maxConcurrent = Math.max(maxConcurrent, concurrent);
            maxWaited = Math.max(maxWaited, waited);
        }
        assertThat(maxConcurrent).isEqualTo(2);
        assertThat(maxWaited).isGreaterThanOrEqualTo(350); // a terceira dupla espera as duas primeiras: ~400 ms
    }

    @Test
    void theResponseHasTheProduct() throws Exception {
        String id = createProduct("KB-001");

        mvc.perform(post("/api/products/{id}/labels", id).header("X-Api-Key", KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(id))
                .andExpect(jsonPath("$.sku").value("KB-001"))
                .andExpect(jsonPath("$.concurrent").value(1));
    }

    @Test
    void withoutTheKeyIs401() throws Exception {
        expectProblem(mvc.perform(post("/api/products/{id}/labels", MISSING_ID)), 401, "15.5.2", "Unauthorized",
                "/api/products/" + MISSING_ID + "/labels");
    }

    @Test
    void missingProductIs404() throws Exception {
        expectProblem(mvc.perform(post("/api/products/{id}/labels", MISSING_ID).header("X-Api-Key", KEY)), 404, "15.5.5",
                "Product not found", "/api/products/" + MISSING_ID + "/labels");
    }
}
