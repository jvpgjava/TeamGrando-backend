package io.github.jvpgjava.teamgrando.bootstrap.web;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.error.FieldViolation;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

@Component
public class ProblemDetailsFactory {

    private static final String PROBLEM_TYPE_BASE = "https://teamgrando.io/problems/";

    public ProblemDetail create(
            HttpStatus status,
            ErrorCode errorCode,
            String title,
            String detail,
            HttpServletRequest request) {
        return create(status, errorCode, title, detail, request, List.of());
    }

    public ProblemDetail create(
            HttpStatus status,
            ErrorCode errorCode,
            String title,
            String detail,
            HttpServletRequest request,
            List<FieldViolation> violations) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(PROBLEM_TYPE_BASE + errorCode.slug()));
        problem.setTitle(title);
        if (request != null && request.getRequestURI() != null) {
            problem.setInstance(URI.create(request.getRequestURI()));
        }
        problem.setProperty("code", errorCode.name());
        problem.setProperty("traceId", RequestIdFilter.resolve(request));
        if (violations != null && !violations.isEmpty()) {
            problem.setProperty("errors", violations);
        }
        return problem;
    }
}
