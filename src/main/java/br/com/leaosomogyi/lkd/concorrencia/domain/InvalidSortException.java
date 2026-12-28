package br.com.leaosomogyi.lkd.concorrencia.domain;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * {@code sort} por um campo fora da lista branca: 400 com o MESMO corpo de um erro de validação ({@code errors.sort}). Quem
 * chama a API não precisa saber que esta checagem não veio do Bean Validation.
 */
public class InvalidSortException extends ErrorResponseException {

    public InvalidSortException(String message) {
        super(HttpStatus.BAD_REQUEST, problem(message), null);
    }

    private static ProblemDetail problem(String message) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "See the 'errors' field for details.");
        problem.setTitle("One or more validation errors occurred.");
        problem.setProperty("errors", Map.of("sort", List.of(message)));
        return problem;
    }
}
