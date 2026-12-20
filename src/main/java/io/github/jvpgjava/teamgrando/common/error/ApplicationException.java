package io.github.jvpgjava.teamgrando.common.error;

public class ApplicationException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Long retryAfterSeconds;

    public ApplicationException(ErrorCode errorCode, String safeDetail) {
        this(errorCode, safeDetail, null);
    }

    public ApplicationException(ErrorCode errorCode, String safeDetail, Long retryAfterSeconds) {
        super(safeDetail);
        this.errorCode = errorCode;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public ErrorCode errorCode() {
        return errorCode;
    }

    public Long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
