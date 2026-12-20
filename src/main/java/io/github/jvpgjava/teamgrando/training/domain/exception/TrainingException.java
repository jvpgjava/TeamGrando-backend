package io.github.jvpgjava.teamgrando.training.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public final class TrainingException extends ApplicationException {

    public TrainingException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
