package io.github.jvpgjava.teamgrando.identity.application.port.out;

import io.github.jvpgjava.teamgrando.identity.domain.model.AuthSession;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuthSessionRepository {

    Optional<AuthSession> findById(UUID id);

    Optional<AuthSession> findByRefreshTokenHash(String refreshTokenHash);

    List<AuthSession> findActiveByAccountId(UUID accountId, Instant now);

    AuthSession save(AuthSession session);

    void revokeFamily(UUID familyId, Instant now, String reason);

    void revokeAllByAccountId(UUID accountId, Instant now, String reason);
}
