package com.wiremit.transfers.common;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.net.URI;
import java.util.Map;

/** Builds the one error shape the API uses everywhere: RFC 7807 ProblemDetail plus requestId. */
public final class Problems {

    private Problems() {}

    public static ProblemDetail of(HttpStatus status, String detail, HttpServletRequest request) {
        return withRequestInfo(ProblemDetail.forStatusAndDetail(status, detail), request);
    }

    public static ProblemDetail invalidRequest(String detail, Map<String, String> errors, HttpServletRequest request) {
        ProblemDetail problem = of(HttpStatus.BAD_REQUEST, detail, request);
        problem.setTitle("Invalid request");
        if (errors != null) {
            problem.setProperty("errors", errors);
        }
        return problem;
    }

    public static ProblemDetail withRequestInfo(ProblemDetail problem, HttpServletRequest request) {
        problem.setInstance(URI.create(request.getRequestURI()));
        // Lets a client quote the id from an error, and lets us find the matching log lines.
        problem.setProperty("requestId", MDC.get(RequestIdFilter.MDC_KEY));
        return problem;
    }
}
