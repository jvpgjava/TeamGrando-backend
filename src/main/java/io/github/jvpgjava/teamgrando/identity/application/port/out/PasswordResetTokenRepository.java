package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.PasswordResetToken;
import java.util.Optional;

public interface PasswordResetTokenRepository {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    PasswordResetToken save(PasswordResetToken token);
}
