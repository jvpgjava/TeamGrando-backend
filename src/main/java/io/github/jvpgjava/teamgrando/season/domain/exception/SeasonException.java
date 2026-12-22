package io.github.jvpgjava.teamgrando.season.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public final class SeasonException extends ApplicationException {

    public SeasonException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
