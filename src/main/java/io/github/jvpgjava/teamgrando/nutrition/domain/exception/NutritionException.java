package io.github.jvpgjava.teamgrando.nutrition.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public final class NutritionException extends ApplicationException {

    public NutritionException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
