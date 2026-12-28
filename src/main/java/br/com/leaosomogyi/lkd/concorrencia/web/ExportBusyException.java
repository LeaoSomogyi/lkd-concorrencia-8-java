package br.com.leaosomogyi.lkd.concorrencia.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** 503 lançado pelo {@link ExportLimitInterceptor}, com {@code Retry-After}: quem chamou sabe quando tentar de novo. */
public class ExportBusyException extends ErrorResponseException {

    private static final String RETRY_AFTER_SECONDS = "1";

    public ExportBusyException() {
        super(HttpStatus.SERVICE_UNAVAILABLE, problem(), null);
        getHeaders().set(HttpHeaders.RETRY_AFTER, RETRY_AFTER_SECONDS);
    }

    private static ProblemDetail problem() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "The export is busy. Try again in a moment.");
        problem.setTitle("Too many concurrent requests");
        return problem;
    }
}
