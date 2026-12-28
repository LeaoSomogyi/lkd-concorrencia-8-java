package br.com.leaosomogyi.lkd.concorrencia;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

/**
 * Base dos testes da API com o contexto INTEIRO ({@code @SpringBootTest}): resolver do {@code Pageable} com o teto do
 * {@code application.yml}, validação, interceptor, advice e springdoc, como em produção.
 * <p>
 * CUIDADO: o MockMvc não tem Tomcat e roda o controller na thread do próprio teste. Serve para o contrato; quem prova em que
 * thread a requisição roda são os testes com servidor de verdade ({@link AbstractTomcatTest}).
 */
@SpringBootTest
@AutoConfigureMockMvc
public abstract class AbstractApplicationTest extends AbstractFakeRepositoryTest {

    protected static final String KEY = "lkd-demo-key";
    protected static final String MISSING_ID = "000000000000000000000000";
    protected static final String TYPE = "https://tools.ietf.org/html/rfc9110#section-";
    protected static final String VALIDATION = "One or more validation errors occurred.";

    @Autowired
    protected MockMvc mvc;

    protected ResultActions postProduct(String body) throws Exception {
        return mvc.perform(json(post("/api/products"), body));
    }

    protected ResultActions putProduct(String id, String body) throws Exception {
        return mvc.perform(json(put("/api/products/{id}", id), body));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.header("X-Api-Key", KEY).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    protected String createProduct(String sku) throws Exception {
        return createProduct("Teclado", sku, "199.90", 10);
    }

    protected String createProduct(String name, String sku, String price, int stock) throws Exception {
        String created = postProduct(product(name, sku, price, stock))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return JsonPath.read(created, "$.id");
    }

    protected static String product(String sku) {
        return product("Teclado", sku, "199.90", 10);
    }

    protected static String product(String name, String sku, String price, int stock) {
        return "{\"name\":\"" + name + "\",\"sku\":\"" + sku + "\",\"price\":" + price + ",\"stock\":" + stock + "}";
    }

    /** Corpo do PUT: o mesmo produto, mais a versão que o cliente leu. */
    protected static String productWithVersion(String sku, long version) {
        return "{\"name\":\"Teclado 2\",\"sku\":\"" + sku + "\",\"price\":149.90,\"stock\":5,\"version\":" + version + "}";
    }

    /** O que TODO erro tem de ter, venha de onde vier. */
    protected static void expectProblem(ResultActions result, int status, String section, String title, String instance)
            throws Exception {
        String correlationId = result.andReturn().getResponse().getHeader("X-Correlation-Id");
        result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(header().exists("X-Correlation-Id"))
                .andExpect(jsonPath("$.type").value(TYPE + section))
                .andExpect(jsonPath("$.title").value(title))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(jsonPath("$.instance").value(instance))
                .andExpect(jsonPath("$.correlationId").value(correlationId));
    }
}
