package io.github.jvpgjava.teamgrando.identity.domain.service;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import io.github.jvpgjava.teamgrando.identity.domain.model.EmailAddress;
import java.util.Locale;
import java.util.Set;

public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;
    public static final int MAX_LENGTH = 128;

    private static final Set<String> BLOCKED_COMMON_PASSWORDS =
            Set.of(
                    "123456789012",
                    "password1234",
                    "qwerty123456",
                    "teamgrando123",
                    "admin1234567",
                    "letmein12345",
                    "iloveyou1234",
                    "changeme1234",
                    "aaaaaaaaaaaa",
                    "000000000000");

    private PasswordPolicy() {}

    public static void validate(String rawPassword, EmailAddress email) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new IdentityException(ErrorCode.UNPROCESSABLE_ENTITY, "Senha é obrigatória.");
        }
        if (rawPassword.length() < MIN_LENGTH || rawPassword.length() > MAX_LENGTH) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "A senha deve conter entre "
                            + MIN_LENGTH
                            + " e "
                            + MAX_LENGTH
                            + " caracteres.");
        }
        String normalized = rawPassword.trim().toLowerCase(Locale.ROOT);
        if (BLOCKED_COMMON_PASSWORDS.contains(normalized)) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "A senha escolhida é muito comum; utilize uma frase-senha única.");
        }
        if (email != null) {
            String localPart = email.localPart();
            if (localPart.length() >= 4 && normalized.contains(localPart)) {
                throw new IdentityException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "A senha não deve conter o endereço de e-mail do usuário.");
            }
        }
    }
}
