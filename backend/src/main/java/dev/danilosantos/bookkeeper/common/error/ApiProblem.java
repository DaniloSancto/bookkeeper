package dev.danilosantos.bookkeeper.common.error;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

/**
 * The single error contract of the API: an RFC 9457 problem ({@code application/problem+json}) carrying a
 * stable, machine-readable {@code code}. Clients branch on {@code code}, never on {@code detail}, which is
 * human-readable and may change. Extra context (e.g. what a cascade would affect) goes in further properties.
 */
public final class ApiProblem {

    public static final String CODE = "code";

    private ApiProblem() {
    }

    public static ProblemDetail of(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty(CODE, code);
        return problem;
    }
}
