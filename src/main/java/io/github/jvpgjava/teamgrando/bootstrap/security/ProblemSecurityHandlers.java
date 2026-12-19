package io.github.jvpgjava.teamgrando.bootstrap.security;

import io.github.jvpgjava.teamgrando.bootstrap.web.ProblemDetailsFactory;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class ProblemSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ProblemDetailsFactory problemDetailsFactory;
    private final ObjectMapper objectMapper;

    public ProblemSecurityHandlers(
            ProblemDetailsFactory problemDetailsFactory, ObjectMapper objectMapper) {
        this.problemDetailsFactory = problemDetailsFactory;
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException)
            throws IOException {
        ProblemDetail problem =
                problemDetailsFactory.create(
                        HttpStatus.UNAUTHORIZED,
                        ErrorCode.UNAUTHORIZED,
                        "Autenticação necessária",
                        "Credenciais válidas são obrigatórias para acessar este recurso.",
                        request);
        writeProblem(response, HttpStatus.UNAUTHORIZED, problem);
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException)
            throws IOException {
        ProblemDetail problem =
                problemDetailsFactory.create(
                        HttpStatus.FORBIDDEN,
                        ErrorCode.FORBIDDEN,
                        "Acesso negado",
                        "Você não possui permissão para acessar este recurso.",
                        request);
        writeProblem(response, HttpStatus.FORBIDDEN, problem);
    }

    private void writeProblem(
            HttpServletResponse response, HttpStatus status, ProblemDetail problem)
            throws IOException {
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
