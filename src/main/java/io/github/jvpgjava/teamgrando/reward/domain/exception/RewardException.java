package io.github.jvpgjava.teamgrando.reward.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public final class RewardException extends ApplicationException {

    public RewardException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}
