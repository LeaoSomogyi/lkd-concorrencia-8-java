package br.com.leaosomogyi.lkd.concorrencia;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import br.com.leaosomogyi.lkd.concorrencia.controller.ProductController;
import br.com.leaosomogyi.lkd.concorrencia.repository.ProductRepository;
import br.com.leaosomogyi.lkd.concorrencia.service.AvailabilityService;
import br.com.leaosomogyi.lkd.concorrencia.service.ExportService;
import br.com.leaosomogyi.lkd.concorrencia.service.LabelService;
import br.com.leaosomogyi.lkd.concorrencia.service.ProductService;
import br.com.leaosomogyi.lkd.concorrencia.service.QuoteService;

/**
 * A fatia web sobe sem nada do Mongo. Se alguém mover o {@code @EnableMongoAuditing} para a classe {@code *Application}, este
 * teste quebra: a auditoria pediria um {@code mongoMappingContext} que não existe na fatia.
 */
@WebMvcTest(ProductController.class)
@Import(ProductService.class)
class WebSliceTest {

    @MockitoBean
    ProductRepository repository;

    @MockitoBean
    AvailabilityService availability;

    @MockitoBean
    QuoteService quotes;

    @MockitoBean
    LabelService labels;

    @MockitoBean
    ExportService exports;

    @Autowired
    MockMvc mvc;

    @Test
    void theSliceStartsWithoutMongo() throws Exception {
        when(repository.findById("42")).thenReturn(Optional.empty());

        mvc.perform(get("/api/products/42")).andExpect(status().isNotFound());
    }

    @Test
    void unhandledExceptionIs500WithoutLeakingTheMessage() throws Exception {
        when(repository.findById("42")).thenThrow(new IllegalStateException("falha proposital"));

        mvc.perform(get("/api/products/42"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.instance").value("/api/products/42"))
                .andExpect(content().string(not(containsString("falha proposital"))));
    }
}
