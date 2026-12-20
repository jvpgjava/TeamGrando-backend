package io.github.jvpgjava.teamgrando.media.domain.exception;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;

public class MediaException extends ApplicationException {

    public MediaException(ErrorCode errorCode, String safeDetail) {
        super(errorCode, safeDetail);
    }
}
