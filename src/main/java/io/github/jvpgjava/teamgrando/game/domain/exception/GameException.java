package io.github.jvpgjava.teamgrando.game.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public final class GameException extends ApplicationException {

    public GameException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
