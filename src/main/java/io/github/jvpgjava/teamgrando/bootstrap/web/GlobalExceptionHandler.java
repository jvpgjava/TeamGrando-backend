package io.github.jvpgjava.teamgrando.bootstrap.web;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.error.FieldViolation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ProblemDetailsFactory problemDetailsFactory;

    public GlobalExceptionHandler(ProblemDetailsFactory problemDetailsFactory) {
        this.problemDetailsFactory = problemDetailsFactory;
    }

    @ExceptionHandler(ApplicationException.class)
    public ResponseEntity<ProblemDetail> handleApplicationException(
            ApplicationException ex, HttpServletRequest request) {
        HttpStatus status = mapStatus(ex.errorCode());
        ProblemDetail problem =
                problemDetailsFactory.create(
                        status, ex.errorCode(), mapTitle(ex.errorCode()), ex.getMessage(), request);
        ResponseEntity.BodyBuilder builder =
                ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (ex.errorCode() == ErrorCode.RATE_LIMITED && ex.retryAfterSeconds() != null) {
            builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.retryAfterSeconds()));
        }
        return builder.body(problem);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ProblemDetail> handleMaxUploadSize(
            MaxUploadSizeExceededException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.CONTENT_TOO_LARGE,
                problemDetailsFactory.create(
                        HttpStatus.CONTENT_TOO_LARGE,
                        ErrorCode.PAYLOAD_TOO_LARGE,
                        "Arquivo excede o tamanho máximo permitido",
                        "O arquivo enviado ultrapassa o limite configurado.",
                        request));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ProblemDetail> handleMissingHeader(
            MissingRequestHeaderException ex, HttpServletRequest request) {
        if (HttpHeaders.IF_MATCH.equalsIgnoreCase(ex.getHeaderName())) {
            return respond(
                    HttpStatus.PRECONDITION_FAILED,
                    problemDetailsFactory.create(
                            HttpStatus.PRECONDITION_FAILED,
                            ErrorCode.PRECONDITION_REQUIRED,
                            "Pré-condição obrigatória",
                            "O cabeçalho If-Match é obrigatório para esta atualização.",
                            request));
        }
        return respond(
                HttpStatus.BAD_REQUEST,
                problemDetailsFactory.create(
                        HttpStatus.BAD_REQUEST,
                        ErrorCode.VALIDATION_ERROR,
                        "Cabeçalho obrigatório ausente",
                        "O cabeçalho obrigatório " + ex.getHeaderName() + " não foi informado.",
                        request));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.BAD_REQUEST,
                problemDetailsFactory.create(
                        HttpStatus.BAD_REQUEST,
                        ErrorCode.VALIDATION_ERROR,
                        "Parâmetro inválido",
                        "O parâmetro informado possui formato inválido.",
                        request));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<FieldViolation> violations =
                ex.getBindingResult().getFieldErrors().stream()
                        .map(error ->
                                new FieldViolation(
                                        error.getField(),
                                        error.getCode() != null
                                                ? error.getCode()
                                                : ErrorCode.VALIDATION_ERROR.name(),
                                        error.getDefaultMessage() != null
                                                ? error.getDefaultMessage()
                                                : "Valor inválido."))
                        .toList();
        return respond(
                HttpStatus.BAD_REQUEST,
                problemDetailsFactory.create(
                        HttpStatus.BAD_REQUEST,
                        ErrorCode.VALIDATION_ERROR,
                        "Dados de entrada inválidos",
                        "Verifique os campos informados e tente novamente.",
                        request,
                        violations));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<FieldViolation> violations =
                ex.getConstraintViolations().stream()
                        .map(violation ->
                                new FieldViolation(
                                        violation.getPropertyPath().toString(),
                                        ErrorCode.VALIDATION_ERROR.name(),
                                        violation.getMessage()))
                        .toList();
        return respond(
                HttpStatus.BAD_REQUEST,
                problemDetailsFactory.create(
                        HttpStatus.BAD_REQUEST,
                        ErrorCode.VALIDATION_ERROR,
                        "Dados de entrada inválidos",
                        "Verifique os parâmetros informados e tente novamente.",
                        request,
                        violations));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableMessage(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.BAD_REQUEST,
                problemDetailsFactory.create(
                        HttpStatus.BAD_REQUEST,
                        ErrorCode.MALFORMED_REQUEST,
                        "Requisição malformada",
                        "O corpo da requisição não pôde ser interpretado ou contém campos não"
                                + " permitidos.",
                        request));
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ProblemDetail> handleNoResourceFound(
            NoResourceFoundException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.NOT_FOUND,
                problemDetailsFactory.create(
                        HttpStatus.NOT_FOUND,
                        ErrorCode.RESOURCE_NOT_FOUND,
                        "Recurso não encontrado",
                        "O recurso solicitado não foi encontrado.",
                        request));
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.METHOD_NOT_ALLOWED,
                problemDetailsFactory.create(
                        HttpStatus.METHOD_NOT_ALLOWED,
                        ErrorCode.METHOD_NOT_ALLOWED,
                        "Método HTTP não permitido",
                        "O método HTTP utilizado não é suportado neste endpoint.",
                        request));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                problemDetailsFactory.create(
                        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        ErrorCode.UNSUPPORTED_MEDIA_TYPE,
                        "Tipo de mídia não suportado",
                        "O Content-Type informado não é aceito por este endpoint.",
                        request));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(
            AuthenticationException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.UNAUTHORIZED,
                problemDetailsFactory.create(
                        HttpStatus.UNAUTHORIZED,
                        ErrorCode.UNAUTHORIZED,
                        "Autenticação necessária",
                        "Credenciais válidas são obrigatórias para acessar este recurso.",
                        request));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {
        return respond(
                HttpStatus.FORBIDDEN,
                problemDetailsFactory.create(
                        HttpStatus.FORBIDDEN,
                        ErrorCode.FORBIDDEN,
                        "Acesso negado",
                        "Você não possui permissão para executar esta operação.",
                        request));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(
            Exception ex, HttpServletRequest request) {
        log.error(
                "Unexpected internal error processing path={}",
                request != null ? request.getRequestURI() : "unknown",
                ex);
        return respond(
                HttpStatus.INTERNAL_SERVER_ERROR,
                problemDetailsFactory.create(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        ErrorCode.INTERNAL_ERROR,
                        "Erro interno do servidor",
                        "Ocorreu um erro inesperado ao processar a solicitação.",
                        request));
    }

    private ResponseEntity<ProblemDetail> respond(HttpStatus status, ProblemDetail problem) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    private static HttpStatus mapStatus(ErrorCode code) {
        return switch (code) {
            case VALIDATION_ERROR, MALFORMED_REQUEST -> HttpStatus.BAD_REQUEST;
            case UNAUTHORIZED, INVALID_CREDENTIALS, INVALID_TOKEN -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN, ACCOUNT_SUSPENDED, MFA_REQUIRED -> HttpStatus.FORBIDDEN;
            case RESOURCE_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case METHOD_NOT_ALLOWED -> HttpStatus.METHOD_NOT_ALLOWED;
            case PAYLOAD_TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
            case UNSUPPORTED_MEDIA_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE;
            case REQUESTED_RANGE_NOT_SATISFIABLE -> HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE;
            case CONFLICT, IDEMPOTENCY_CONFLICT, LAST_OWNER_PROTECTED -> HttpStatus.CONFLICT;
            case PRECONDITION_REQUIRED, STALE_VERSION -> HttpStatus.PRECONDITION_FAILED;
            case UNPROCESSABLE_ENTITY -> HttpStatus.UNPROCESSABLE_CONTENT;
            case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
            case SERVICE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
    }

    private static String mapTitle(ErrorCode code) {
        return switch (code) {
            case VALIDATION_ERROR -> "Dados de entrada inválidos";
            case MALFORMED_REQUEST -> "Requisição malformada";
            case UNAUTHORIZED -> "Autenticação necessária";
            case INVALID_CREDENTIALS -> "Credenciais inválidas";
            case INVALID_TOKEN -> "Token inválido ou expirado";
            case MFA_REQUIRED -> "Verificação MFA obrigatória";
            case FORBIDDEN -> "Acesso negado";
            case ACCOUNT_SUSPENDED -> "Conta suspensa";
            case RESOURCE_NOT_FOUND -> "Recurso não encontrado";
            case METHOD_NOT_ALLOWED -> "Método HTTP não permitido";
            case PAYLOAD_TOO_LARGE -> "Payload excede o limite permitido";
            case UNSUPPORTED_MEDIA_TYPE -> "Tipo de mídia não suportado";
            case REQUESTED_RANGE_NOT_SATISFIABLE -> "Intervalo de bytes inválido";
            case CONFLICT -> "Conflito de estado";
            case IDEMPOTENCY_CONFLICT -> "Conflito de idempotência";
            case LAST_OWNER_PROTECTED -> "Último proprietário protegido";
            case PRECONDITION_REQUIRED -> "Pré-condição obrigatória";
            case STALE_VERSION -> "Versão desatualizada";
            case UNPROCESSABLE_ENTITY -> "Regra de negócio violada";
            case RATE_LIMITED -> "Limite de requisições excedido";
            case SERVICE_UNAVAILABLE -> "Serviço temporariamente indisponível";
            case INTERNAL_ERROR -> "Erro interno do servidor";
        };
    }
}
