package br.com.leaosomogyi.lkd.concorrencia.domain;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** SKU já usado por outro produto: 409 com a extensão {@code sku}. Nasce quando o índice {@code sku_unique} recusa a escrita. */
public class DuplicateSkuException extends ErrorResponseException {

    public DuplicateSkuException(String sku) {
        super(HttpStatus.CONFLICT, problem(sku), null);
    }

    private static ProblemDetail problem(String sku) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "A product with SKU '" + sku + "' already exists.");
        problem.setTitle("SKU already exists");
        problem.setProperty("sku", sku);
        return problem;
    }
}
