package io.github.jvpgjava.teamgrando.bootstrap.web;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import java.net.URI;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

class GlobalExceptionHandlerTest {

    private final ProblemDetailsFactory factory = new ProblemDetailsFactory();
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(factory);

    @Test
    void unexpectedExceptionReturnsSanitizedRfc9457WithoutInternalMessageOrQueryParams() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/private");
        request.setQueryString("secret=do-not-leak");
        request.setAttribute(RequestIdFilter.REQUEST_ATTRIBUTE, "trace-12345678");

        ResponseEntity<ProblemDetail> response =
                handler.handleUnexpected(
                        new IllegalStateException("SELECT * FROM secret_table password=123"),
                        request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        ProblemDetail body = response.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getType())
                .isEqualTo(URI.create("https://teamgrando.io/problems/internal-error"));
        assertThat(body.getInstance()).isEqualTo(URI.create("/api/v1/private"));
        assertThat(body.getDetail()).doesNotContain("SELECT", "secret_table", "password");
        assertThat(body.getProperties())
                .containsEntry("code", ErrorCode.INTERNAL_ERROR.name())
                .containsEntry("traceId", "trace-12345678");
    }

    @Test
    void securityExceptionsMapToUnauthorizedAndForbiddenProblemDetails() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin");
        request.setAttribute(RequestIdFilter.REQUEST_ATTRIBUTE, "trace-sec-1234");

        ResponseEntity<ProblemDetail> unauth =
                handler.handleAuthentication(new BadCredentialsException("raw reason"), request);
        ResponseEntity<ProblemDetail> forbidden =
                handler.handleAccessDenied(new AccessDeniedException("internal acl"), request);

        assertThat(unauth.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(unauth.getBody()).isNotNull();
        assertThat(unauth.getBody().getProperties())
                .containsEntry("code", ErrorCode.UNAUTHORIZED.name())
                .containsEntry("traceId", "trace-sec-1234");
        assertThat(unauth.getBody().getDetail()).doesNotContain("raw reason");

        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(forbidden.getBody()).isNotNull();
        assertThat(forbidden.getBody().getProperties())
                .containsEntry("code", ErrorCode.FORBIDDEN.name())
                .containsEntry("traceId", "trace-sec-1234");
        assertThat(forbidden.getBody().getDetail()).doesNotContain("internal acl");
    }
}
