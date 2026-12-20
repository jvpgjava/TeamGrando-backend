package io.github.jvpgjava.teamgrando.progression.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public final class ProgressionException extends ApplicationException {

    public ProgressionException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
