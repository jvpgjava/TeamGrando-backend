package io.github.jvpgjava.teamgrando.identity.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class Invitation {

    private final UUID id;
    private final UUID accountId;
    private final String tokenHash;
    private final UUID invitedBy;
    private final Instant expiresAt;
    private Instant usedAt;
    private Instant revokedAt;
    private final Instant createdAt;

    public Invitation(
            UUID id,
            UUID accountId,
            String tokenHash,
            UUID invitedBy,
            Instant expiresAt,
            Instant usedAt,
            Instant revokedAt,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.tokenHash = Objects.requireNonNull(tokenHash, "tokenHash");
        this.invitedBy = Objects.requireNonNull(invitedBy, "invitedBy");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.usedAt = usedAt;
        this.revokedAt = revokedAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public boolean isUsableAt(Instant now) {
        return usedAt == null && revokedAt == null && now.isBefore(expiresAt);
    }

    public void consume(Instant now) {
        if (!isUsableAt(now)) {
            throw new IdentityException(
                    ErrorCode.INVALID_TOKEN, "Convite inválido, expirado ou já utilizado.");
        }
        this.usedAt = now;
    }

    public void revoke(Instant now) {
        if (this.revokedAt == null && this.usedAt == null) {
            this.revokedAt = now;
        }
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

    public UUID invitedBy() {
        return invitedBy;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public Instant usedAt() {
        return usedAt;
    }

    public Instant revokedAt() {
        return revokedAt;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
