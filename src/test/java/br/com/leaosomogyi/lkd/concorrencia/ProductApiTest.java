package br.com.leaosomogyi.lkd.concorrencia;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** CRUD e chave de API. */
class ProductApiTest extends AbstractApplicationTest {

    @Test
    void createReadDelete() throws Exception {
        postProduct(product("KB-002"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/products/")))
                .andExpect(content().string(containsString("\"price\":199.90")));

        String id = createProduct("KB-001");
        mvc.perform(get("/api/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("KB-001"))
                .andExpect(jsonPath("$.createdAt", endsWith("Z")));

        mvc.perform(delete("/api/products/{id}", id).header("X-Api-Key", KEY)).andExpect(status().isNoContent());
        expectNotFound(mvc.perform(delete("/api/products/{id}", id).header("X-Api-Key", KEY)), id);
    }

    /** Ordem dos campos, escala do decimal e datas: o contrato inteiro numa linha. */
    @Test
    void theJsonHasTheContractFieldsInOrder() throws Exception {
        String id = createProduct("KB-001");

        mvc.perform(get("/api/products/{id}", id)).andExpect(content().string("{\"id\":\"" + id + "\",\"name\":\"Teclado\","
                + "\"sku\":\"KB-001\",\"price\":199.90,\"stock\":10,\"createdAt\":\"2026-12-25T10:00:00.123Z\","
                + "\"updatedAt\":\"2026-12-25T10:00:00.123Z\",\"version\":0}"));
    }

    @Test
    void unknownOrInvalidIdIs404() throws Exception {
        expectNotFound(mvc.perform(get("/api/products/{id}", MISSING_ID)), MISSING_ID);
        expectNotFound(mvc.perform(get("/api/products/{id}", "nao-e-objectid")), "nao-e-objectid");
    }

    @Test
    void postWithAnExistingSkuIs409() throws Exception {
        createProduct("KB-001");

        ResultActions result = postProduct(product("KB-001"));

        expectProblem(result, 409, "15.5.10", "SKU already exists", "/api/products");
        result.andExpect(jsonPath("$.detail").value("A product with SKU 'KB-001' already exists."))
                .andExpect(jsonPath("$.sku").value("KB-001"));
    }

    // ------------------------------------------------------------------------------------ chave

    @Test
    void theFourWritesRequireTheKey() throws Exception {
        String id = createProduct("KB-001");
        List<MockHttpServletRequestBuilder> writes = List.of(
                post("/api/products").content(product("KB-002")),
                put("/api/products/{id}", id).content(productWithVersion("KB-001", 0)),
                post("/api/products/{id}/labels", id),
                delete("/api/products/{id}", id));

        for (MockHttpServletRequestBuilder write : writes) {
            mvc.perform(write.contentType(MediaType.APPLICATION_JSON))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.detail").value("Missing X-Api-Key header."));
        }
        mvc.perform(get("/api/products/{id}", id)).andExpect(jsonPath("$.version").value(0));
    }

    private static void expectNotFound(ResultActions result, String id) throws Exception {
        expectProblem(result, 404, "15.5.5", "Product not found", "/api/products/" + id);
        result.andExpect(jsonPath("$.detail").value("Product '" + id + "' was not found."));
    }
}
