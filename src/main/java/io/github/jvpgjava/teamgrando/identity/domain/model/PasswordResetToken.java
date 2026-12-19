package io.github.jvpgjava.teamgrando.identity.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class PasswordResetToken {

    private final UUID id;
    private final UUID accountId;
    private final String tokenHash;
    private final Instant expiresAt;
    private Instant usedAt;
    private final Instant createdAt;

    public PasswordResetToken(
            UUID id,
            UUID accountId,
            String tokenHash,
            Instant expiresAt,
            Instant usedAt,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.usedAt = usedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public boolean isUsableAt(Instant now) {
        return usedAt == null && now.isBefore(expiresAt);
    }

    public void consume(Instant now) {
        if (!isUsableAt(now)) {
            throw new IdentityException(
                    ErrorCode.INVALID_TOKEN,
                    "Token de redefinição inválido, expirado ou já utilizado.");
        }
        this.usedAt = now;
    }

    public UUID id() {
        return id;
    }

    public UUID accountId() {
        return accountId;
    }

    public String tokenHash() {
        return tokenHash;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public Instant usedAt() {
        return usedAt;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
