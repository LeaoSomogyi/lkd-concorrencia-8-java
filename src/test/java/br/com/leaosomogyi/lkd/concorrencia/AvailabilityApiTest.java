package br.com.leaosomogyi.lkd.concorrencia;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;

/** Peça 2: a rota que passa quase todo o tempo esperando. */
class AvailabilityApiTest extends AbstractApplicationTest {

    @Test
    void inStock() throws Exception {
        String id = createProduct("KB-001");

        mvc.perform(get("/api/products/{id}/availability", id))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"productId\":\"" + id + "\",\"available\":true,\"stock\":10}"));
    }

    @Test
    void outOfStock() throws Exception {
        String id = createProduct("Mouse", "MS-001", "49.90", 0);

        mvc.perform(get("/api/products/{id}/availability", id))
                .andExpect(jsonPath("$.available").value(false))
                .andExpect(jsonPath("$.stock").value(0));
    }

    @Test
    void missingProductIs404() throws Exception {
        expectProblem(mvc.perform(get("/api/products/{id}/availability", MISSING_ID)), 404, "15.5.5", "Product not found",
                "/api/products/" + MISSING_ID + "/availability");
    }
}
