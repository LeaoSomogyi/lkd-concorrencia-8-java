package br.com.leaosomogyi.lkd.concorrencia;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** PUT com {@code version}: concorrência otimista, auditoria e documentos anteriores ao post #7. */
class OptimisticLockingApiTest extends AbstractApplicationTest {

    private static final String CREATED = "2026-12-25T10:00:00.123Z";
    private static final String FIVE_MINUTES_LATER = "2026-12-25T10:05:00.123Z";

    @Test
    void theRightVersionIs200AndIncrements() throws Exception {
        String id = createProduct("KB-001");
        CLOCK.advance(Duration.ofMinutes(5));

        putProduct(id, productWithVersion("KB-001", 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Teclado 2"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.createdAt").value(CREATED))
                .andExpect(jsonPath("$.updatedAt").value(FIVE_MINUTES_LATER));
    }

    @Test
    void theSecondPutWithTheSameVersionIs409AndWritesNothing() throws Exception {
        String id = createProduct("KB-001");
        putProduct(id, productWithVersion("KB-001", 0)).andExpect(status().isOk());

        ResultActions late = putProduct(id, productWithVersion("KB-009", 0));

        expectVersionConflict(late, id, 0);
        mvc.perform(get("/api/products/{id}", id))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.sku").value("KB-001"));
    }

    @Test
    void aVersionFromTheFutureIsAlso409() throws Exception {
        String id = createProduct("KB-001");

        expectVersionConflict(putProduct(id, productWithVersion("KB-001", 7)), id, 7);
    }

    @Test
    void missingProductIs404BeforeTheConflict() throws Exception {
        ResultActions result = putProduct(MISSING_ID, productWithVersion("KB-001", 0));

        expectProblem(result, 404, "15.5.5", "Product not found", "/api/products/" + MISSING_ID);
    }

    @Test
    void invalidBodyIs400BeforeThe404() throws Exception {
        ResultActions result = putProduct(MISSING_ID, product("KB-001"));

        expectProblem(result, 400, "15.5.1", VALIDATION, "/api/products/" + MISSING_ID);
        result.andExpect(jsonPath("$.errors.version[0]").value("version is required"));
        putProduct(MISSING_ID, productWithVersion("KB-001", -1))
                .andExpect(jsonPath("$.errors.version[0]").value("version must be greater than or equal to 0"));
    }

    @Test
    void theSkuOfAnotherProductIs409() throws Exception {
        createProduct("KB-001");
        String other = createProduct("KB-002");

        ResultActions result = putProduct(other, productWithVersion("KB-001", 0));

        expectProblem(result, 409, "15.5.10", "SKU already exists", "/api/products/" + other);
        result.andExpect(jsonPath("$.sku").value("KB-001"));
        mvc.perform(get("/api/products/{id}", other)).andExpect(jsonPath("$.version").value(0));
    }

    // ------------------------------------------------------------------------------------ documento sem version

    @Test
    void anOldDocumentIsReadAsVersion0() throws Exception {
        String id = REPOSITORY.insertUnversioned("KB-001");

        mvc.perform(get("/api/products/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.updatedAt").isEmpty());
    }

    @Test
    void theFirstPutOnAnOldDocumentCreatesVersion1() throws Exception {
        String id = REPOSITORY.insertUnversioned("KB-001");

        putProduct(id, productWithVersion("KB-001", 0)).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        expectVersionConflict(putProduct(id, productWithVersion("KB-001", 0)), id, 0);
    }

    @Test
    void anyOtherVersionOnAnOldDocumentIs409() throws Exception {
        String id = REPOSITORY.insertUnversioned("KB-001");

        expectVersionConflict(putProduct(id, productWithVersion("KB-001", 1)), id, 1);
    }

    private static void expectVersionConflict(ResultActions result, String id, int expected) throws Exception {
        expectProblem(result, 409, "15.5.10", "Version conflict", "/api/products/" + id);
        result.andExpect(jsonPath("$.detail").value(
                        "Product '" + id + "' was modified by another request (expected version " + expected + ")."))
                .andExpect(jsonPath("$.expectedVersion").value(expected));
    }
}
