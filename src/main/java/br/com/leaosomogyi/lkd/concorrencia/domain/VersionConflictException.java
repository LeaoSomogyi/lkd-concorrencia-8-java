package br.com.leaosomogyi.lkd.concorrencia.domain;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/**
 * Outra requisição gravou antes: 409 com a extensão {@code expectedVersion}. É a tradução da
 * {@code OptimisticLockingFailureException} do Spring Data, que não sabe nada de HTTP.
 */
public class VersionConflictException extends ErrorResponseException {

    public VersionConflictException(String id, long expectedVersion) {
        super(HttpStatus.CONFLICT, problem(id, expectedVersion), null);
    }

    private static ProblemDetail problem(String id, long expectedVersion) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Product '" + id + "' was modified by another request (expected version " + expectedVersion + ").");
        problem.setTitle("Version conflict");
        problem.setProperty("expectedVersion", expectedVersion);
        return problem;
    }
}
