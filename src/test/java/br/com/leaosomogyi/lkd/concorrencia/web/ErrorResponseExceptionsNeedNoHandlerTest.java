package br.com.leaosomogyi.lkd.concorrencia.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;

import br.com.leaosomogyi.lkd.concorrencia.domain.DuplicateSkuException;
import br.com.leaosomogyi.lkd.concorrencia.domain.InvalidSortException;
import br.com.leaosomogyi.lkd.concorrencia.domain.ProductNotFoundException;
import br.com.leaosomogyi.lkd.concorrencia.domain.VersionConflictException;

/** Ninguém escreveu um handler para os erros do domínio: cada exceção carrega o próprio ProblemDetail (post #6). */
class ErrorResponseExceptionsNeedNoHandlerTest {

    @Test
    void noExceptionHandlerMentionsTheDomainExceptions() {
        assertThat(handledBy(ApiExceptionHandler.class.getMethods()))
                .contains(ErrorResponseException.class)
                .doesNotContain(ProductNotFoundException.class, DuplicateSkuException.class, VersionConflictException.class,
                        ExportBusyException.class, InvalidSortException.class, InvalidApiKeyException.class);
    }

    @Test
    void theOnlyHandlerWrittenInThisProjectIsTheCatchAll() {
        assertThat(handledBy(ApiExceptionHandler.class.getDeclaredMethods())).containsExactly(Exception.class);
    }

    @Test
    void theExceptionsCarryTheirOwnProblemDetail() {
        assertThat(ProductNotFoundException.byId("42").getBody().getTitle()).isEqualTo("Product not found");
        DuplicateSkuException duplicate = new DuplicateSkuException("KB-001");
        assertThat(duplicate.getStatusCode().value()).isEqualTo(409);
        assertThat(duplicate.getBody().getProperties()).containsEntry("sku", "KB-001");
        assertThat(new VersionConflictException("42", 3).getBody().getProperties()).containsEntry("expectedVersion", 3L);
    }

    /** Exceções listadas na anotação e, quando a lista está vazia, os tipos dos parâmetros (é a regra do Spring). */
    private static List<Class<?>> handledBy(Method[] methods) {
        return Arrays.stream(methods).flatMap(method -> {
            ExceptionHandler handler = AnnotatedElementUtils.findMergedAnnotation(method, ExceptionHandler.class);
            if (handler == null) {
                return Stream.<Class<?>>empty();
            }
            Class<?>[] declared = handler.value().length > 0 ? handler.value() : method.getParameterTypes();
            return Stream.<Class<?>>of(declared);
        }).toList();
    }
}
