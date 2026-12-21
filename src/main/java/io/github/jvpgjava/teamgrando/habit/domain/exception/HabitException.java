package io.github.jvpgjava.teamgrando.habit.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public final class HabitException extends ApplicationException {

    public HabitException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
