package br.com.leaosomogyi.lkd.concorrencia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.lessThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/** Peças 3, 4 e 5: fan-out, contexto, prazo e cancelamento. Os tempos têm margem larga: a máquina do CI também conta. */
class QuoteApiTest extends AbstractApplicationTest {

    // ------------------------------------------------------------------------------------ fan-out

    /** 100, 150 e 200 ms: a soma daria 450. */
    @Test
    void parallelTakesAsLongAsTheSlowestSupplier() throws Exception {
        String id = createProduct("KB-001");
        quote(id, ""); // aquece

        quote(id, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.productId").value(id))
                .andExpect(jsonPath("$.mode").value("parallel"))
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.elapsedMs", allOf(greaterThanOrEqualTo(190), lessThan(440))))
                .andExpect(jsonPath("$.offers[*].supplier", contains("alfa", "beta", "gama")))
                .andExpect(jsonPath("$.offers[*].status", contains("OK", "OK", "OK")))
                .andExpect(jsonPath("$.bestOffer.supplier").value("gama"))
                .andExpect(content().string(containsString("\"bestOffer\":{\"supplier\":\"gama\",\"price\":185.91}")))
                .andExpect(content().string(containsString("\"status\":\"OK\",\"price\":199.90,")))
                .andExpect(content().string(containsString("\"status\":\"OK\",\"price\":193.90,")));
    }

    @Test
    void sequentialTakesTheSum() throws Exception {
        quote(createProduct("KB-001"), "?mode=sequential")
                .andExpect(jsonPath("$.mode").value("sequential"))
                .andExpect(jsonPath("$.complete").value(true))
                .andExpect(jsonPath("$.elapsedMs", greaterThanOrEqualTo(440)))
                .andExpect(jsonPath("$.offers[*].supplier", contains("alfa", "beta", "gama")));
    }

    /** 0,50 x 0,97 = 0,485 e 0,50 x 0,93 = 0,465: metade para o par, igual ao {@code Math.Round} do .NET. */
    @Test
    void pricesAreRoundedHalfEven() throws Exception {
        quote(createProduct("Clipe", "CL-001", "0.50", 1), "")
                .andExpect(content().string(containsString("\"price\":0.48,")))
                .andExpect(content().string(containsString("\"bestOffer\":{\"supplier\":\"gama\",\"price\":0.46}")));
    }

    // ------------------------------------------------------------------------------------ parâmetros

    @ParameterizedTest
    @ValueSource(strings = {"turbo", "PARALLEL", " parallel"})
    void unknownModeIs400EvenForAMissingProduct(String mode) throws Exception {
        String route = "/api/products/" + MISSING_ID + "/quote";
        ResultActions result = mvc.perform(get(route).param("mode", mode));

        expectProblem(result, 400, "15.5.1", VALIDATION, route);
        result.andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors.mode", hasSize(1)))
                .andExpect(jsonPath("$.errors.mode[0]").value("mode must be one of: parallel, sequential"));
    }

    @Test
    void emptyParametersMeanTheDefaults() throws Exception {
        quote(createProduct("KB-001"), "?mode=&slow=")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("parallel"))
                .andExpect(jsonPath("$.complete").value(true));
    }

    @Test
    void invalidSlowIs400() throws Exception {
        String id = createProduct("KB-001");

        expectProblem(quote(id, "?slow=talvez"), 400, "15.5.1", "Bad Request", "/api/products/" + id + "/quote");
    }

    @Test
    void missingProductIs404() throws Exception {
        expectProblem(quote(MISSING_ID, ""), 404, "15.5.5", "Product not found", "/api/products/" + MISSING_ID + "/quote");
    }

    // ------------------------------------------------------------------------------------ contexto

    @ParameterizedTest
    @ValueSource(strings = {"parallel", "sequential"})
    void theCorrelationIdReachesEverySupplier(String mode) throws Exception {
        String id = createProduct("KB-001");

        mvc.perform(get("/api/products/{id}/quote", id).param("mode", mode).header("X-Correlation-Id", "teste-123"))
                .andExpect(jsonPath("$.offers[*].correlationId", contains("teste-123", "teste-123", "teste-123")));
    }

    // ------------------------------------------------------------------------------------ prazo

    @Test
    void theSlowSupplierBecomesTimeoutAndIsCancelled() throws Exception {
        String id = createProduct("KB-001");
        int cancelled = counter("cancelled");

        quote(id, "?slow=true")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.complete").value(false))
                .andExpect(jsonPath("$.elapsedMs", allOf(greaterThanOrEqualTo(490), lessThan(1500))))
                .andExpect(jsonPath("$.offers[*].status", contains("OK", "TIMEOUT", "OK")))
                .andExpect(content().string(containsString(
                        "{\"supplier\":\"beta\",\"status\":\"TIMEOUT\",\"price\":null,\"correlationId\":null}")))
                .andExpect(jsonPath("$.bestOffer.supplier").value("gama"));

        // A resposta não espera a tarefa interrompida terminar: o contador sobe na thread dela, logo depois.
        for (int i = 0; i < 40 && counter("cancelled") == cancelled; i++) {
            Thread.sleep(50);
        }
        assertThat(counter("cancelled")).isEqualTo(cancelled + 1);
    }

    private ResultActions quote(String id, String query) throws Exception {
        return mvc.perform(get("/api/products/" + id + "/quote" + query));
    }

    private int counter(String name) throws Exception {
        String json = mvc.perform(get("/api/concurrency/counters")).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$." + name);
    }
}
