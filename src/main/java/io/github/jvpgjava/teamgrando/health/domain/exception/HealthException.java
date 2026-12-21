package io.github.jvpgjava.teamgrando.health.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public final class HealthException extends ApplicationException {

    public HealthException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
