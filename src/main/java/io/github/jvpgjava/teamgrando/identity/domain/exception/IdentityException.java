package io.github.jvpgjava.teamgrando.identity.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public class IdentityException extends ApplicationException {

    public IdentityException(ErrorCode errorCode, String safeDetail) {
        super(errorCode, safeDetail);
    }

    public IdentityException(ErrorCode errorCode, String safeDetail, Long retryAfterSeconds) {
        super(errorCode, safeDetail, retryAfterSeconds);
    }
}
