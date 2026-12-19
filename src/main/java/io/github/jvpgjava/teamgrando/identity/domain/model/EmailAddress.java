package io.github.jvpgjava.teamgrando.identity.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import java.util.Locale;
import java.util.regex.Pattern;

public record EmailAddress(String value) {

    private static final int MAX_LENGTH = 255;
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}$");

    public EmailAddress {
        if (value == null || value.isBlank()) {
            throw new IdentityException(ErrorCode.VALIDATION_ERROR, "E-mail é obrigatório.");
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > MAX_LENGTH || !EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new IdentityException(ErrorCode.VALIDATION_ERROR, "E-mail em formato inválido.");
        }
        value = normalized;
    }

    public String localPart() {
        return value.substring(0, value.indexOf('@'));
    }
}
