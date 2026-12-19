package io.github.jvpgjava.teamgrando.identity.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public class IdentityException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Long retryAfterSeconds;

    public IdentityException(ErrorCode errorCode, String safeDetail) {
        this(errorCode, safeDetail, null);
    }

    public IdentityException(ErrorCode errorCode, String safeDetail, Long retryAfterSeconds) {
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
