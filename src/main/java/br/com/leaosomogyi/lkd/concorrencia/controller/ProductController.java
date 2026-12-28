package br.com.leaosomogyi.lkd.concorrencia.controller;

import java.net.URI;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import br.com.leaosomogyi.lkd.concorrencia.config.OpenApiConfig;
import br.com.leaosomogyi.lkd.concorrencia.dto.AvailabilityResponse;
import br.com.leaosomogyi.lkd.concorrencia.dto.ExportResponse;
import br.com.leaosomogyi.lkd.concorrencia.dto.LabelResponse;
import br.com.leaosomogyi.lkd.concorrencia.dto.ProductRequest;
import br.com.leaosomogyi.lkd.concorrencia.dto.ProductResponse;
import br.com.leaosomogyi.lkd.concorrencia.dto.ProductUpdateRequest;
import br.com.leaosomogyi.lkd.concorrencia.dto.QuoteResponse;
import br.com.leaosomogyi.lkd.concorrencia.service.AvailabilityService;
import br.com.leaosomogyi.lkd.concorrencia.service.ExportService;
import br.com.leaosomogyi.lkd.concorrencia.service.LabelService;
import br.com.leaosomogyi.lkd.concorrencia.service.ProductService;
import br.com.leaosomogyi.lkd.concorrencia.service.QuoteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;

/**
 * Catálogo de produtos. O {@link Pageable} chega pronto da query string: o {@code PageableHandlerMethodArgumentResolver} lê
 * {@code page}, {@code size} e {@code sort}, aplica o padrão e o teto ({@code spring.data.web.pageable.max-page-size}) e
 * nunca responde 400: valor estranho vira o padrão. No .NET, o {@code PageRequestParser} escreve essas regras à mão.
 * <p>
 * A rota literal {@code /export} convive com {@code /{id}}: o segmento literal sempre vence a variável, em qualquer ordem de
 * declaração.
 * <p>
 * Repare no que NÃO há aqui: nenhum método devolve {@code CompletableFuture} ou {@code Mono}. Código bloqueante comum, e quem
 * decide se a espera prende uma thread do sistema é o {@code spring.threads.virtual.enabled}. No .NET, todas estas actions são
 * {@code async Task<...>}.
 * <p>
 * Não coloque {@code @Validated} na classe: ele tira do MVC a validação dos parâmetros, e o 400 vira 500 (post #6).
 */
@RestController
@RequestMapping("/api/products")
public class ProductController {

    private static final String PROBLEM_JSON = MediaType.APPLICATION_PROBLEM_JSON_VALUE;

    private final ProductService service;
    private final AvailabilityService availability;
    private final QuoteService quotes;
    private final LabelService labels;
    private final ExportService exports;

    public ProductController(ProductService service, AvailabilityService availability, QuoteService quotes,
                             LabelService labels, ExportService exports) {
        this.service = service;
        this.availability = availability;
        this.quotes = quotes;
        this.labels = labels;
        this.exports = exports;
    }

    // ------------------------------------------------------------------------------------ leitura

    @GetMapping
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "sort por um campo fora da lista",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public PagedModel<ProductResponse> list(
            // O springdoc lê o @ParameterObject e documenta page, size e sort; sem ele, apareceria um objeto "pageable".
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return service.findAll(pageable);
    }

    @GetMapping("/{id}")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Produto inexistente (ou id que não é um ObjectId)",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ProductResponse get(@PathVariable("id") String id) {
        return service.findById(id);
    }

    // ------------------------------------------------------------------------------------ concorrência

    @GetMapping("/{id}/availability")
    @Operation(summary = "Consulta o serviço de estoque (espera simulada de 200 ms)")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public AvailabilityResponse availability(@PathVariable("id") String id) {
        return availability.check(id);
    }

    @GetMapping("/{id}/quote")
    @Operation(summary = "Cota com três fornecedores simulados (100, 150 e 200 ms), em paralelo ou em sequência",
            description = "Em paralelo há um prazo de 500 ms: quem não respondeu sai como TIMEOUT e é cancelado, e a resposta "
                    + "continua 200, com complete = false. Em sequência não há prazo.")
    @ApiResponse(responseCode = "200", description = "OK (completa ou parcial)", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "mode ou slow inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public QuoteResponse quote(
            @PathVariable("id") String id,

            // O defaultValue também vale para "?mode=" (vazio).
            @Parameter(description = "parallel (padrão) ou sequential",
                    schema = @Schema(type = "string", allowableValues = {QuoteService.PARALLEL, QuoteService.SEQUENTIAL},
                            defaultValue = QuoteService.PARALLEL))
            @RequestParam(name = "mode", defaultValue = QuoteService.PARALLEL)
            @Pattern(regexp = QuoteService.PARALLEL + "|" + QuoteService.SEQUENTIAL,
                    message = "mode must be one of: parallel, sequential")
            String mode,

            @Parameter(description = "true faz o fornecedor beta demorar 3000 ms")
            @RequestParam(name = "slow", defaultValue = "false")
            boolean slow) {
        return quotes.quote(id, mode, slow);
    }

    @PostMapping("/{id}/labels")
    @SecurityRequirement(name = OpenApiConfig.API_KEY_SCHEME)
    @Operation(summary = "Imprime a etiqueta do produto: no máximo 2 por vez, o resto espera")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Header X-Api-Key ausente ou errado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public LabelResponse printLabel(@PathVariable("id") String id) {
        return labels.print(id);
    }

    /** O limite não aparece aqui: está no {@code ExportLimitInterceptor}, registrado para esta rota. */
    @GetMapping("/export")
    @Operation(summary = "Relatório pesado (1000 ms): 2 rodando, 2 na fila, o resto recebe 503")
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "503", description = "2 rodando e 2 na fila: tente de novo depois do Retry-After",
            headers = @Header(name = "Retry-After", description = "Segundos", schema = @Schema(type = "integer")),
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ExportResponse export() {
        return exports.export();
    }

    // ------------------------------------------------------------------------------------ escrita

    @PostMapping
    @SecurityRequirement(name = OpenApiConfig.API_KEY_SCHEME)
    @ApiResponse(responseCode = "201", description = "Created", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Campos inválidos (extensão errors) ou JSON inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Header X-Api-Key ausente ou errado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "SKU já existe (extensão sku)",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        ProductResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @SecurityRequirement(name = OpenApiConfig.API_KEY_SCHEME)
    @ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Campos inválidos (extensão errors) ou JSON inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "401", description = "Header X-Api-Key ausente ou errado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "409", description = "A versão mudou (extensão expectedVersion) ou o SKU é de outro produto (extensão sku)",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ProductResponse update(@PathVariable("id") String id, @Valid @RequestBody ProductUpdateRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @SecurityRequirement(name = OpenApiConfig.API_KEY_SCHEME)
    @ApiResponse(responseCode = "204", description = "No Content")
    @ApiResponse(responseCode = "401", description = "Header X-Api-Key ausente ou errado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public ResponseEntity<Void> delete(@PathVariable("id") String id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
