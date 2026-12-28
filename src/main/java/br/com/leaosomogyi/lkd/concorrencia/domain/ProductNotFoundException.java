package br.com.leaosomogyi.lkd.concorrencia.domain;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * 404 que carrega o próprio ProblemDetail: por isso não existe {@code @ExceptionHandler} para ele (o assunto foi o
 * post #6).
 */
public class ProductNotFoundException extends ErrorResponseException {

    private ProductNotFoundException(ProblemDetail problem) {
        super(HttpStatus.NOT_FOUND, problem, null);
    }

    public static ProductNotFoundException byId(String id) {
        return new ProductNotFoundException(problem("Product '" + id + "' was not found."));
    }

    private static ProblemDetail problem(String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, detail);
        problem.setTitle("Product not found");
        return problem;
    }
}
