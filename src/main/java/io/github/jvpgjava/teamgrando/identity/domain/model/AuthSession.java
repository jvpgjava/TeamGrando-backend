package io.github.jvpgjava.teamgrando.identity.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class AuthSession {

    private final UUID id;
    private final UUID accountId;
    private final UUID familyId;
    private final String refreshTokenHash;
    private final SessionTransport transport;
    private final String deviceLabel;
    private final String userAgentMasked;
    private final String ipMasked;
    private final Instant createdAt;
    private Instant lastUsedAt;
    private final Instant expiresAt;
    private final Instant absoluteExpiresAt;
    private Instant rotatedAt;
    private Instant revokedAt;
    private String revocationReason;

    public AuthSession(
            UUID id,
            UUID accountId,
            UUID familyId,
            String refreshTokenHash,
            SessionTransport transport,
            String deviceLabel,
            String userAgentMasked,
            String ipMasked,
            Instant createdAt,
            Instant lastUsedAt,
            Instant expiresAt,
            Instant absoluteExpiresAt,
            Instant rotatedAt,
            Instant revokedAt,
            String revocationReason) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.familyId = Objects.requireNonNull(familyId, "familyId");
        this.refreshTokenHash = Objects.requireNonNull(refreshTokenHash, "refreshTokenHash");
        this.transport = Objects.requireNonNull(transport, "transport");
        this.deviceLabel = deviceLabel == null || deviceLabel.isBlank() ? "unknown" : deviceLabel;
        this.userAgentMasked = userAgentMasked;
        this.ipMasked = ipMasked;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.lastUsedAt = Objects.requireNonNull(lastUsedAt, "lastUsedAt");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");
        this.absoluteExpiresAt = Objects.requireNonNull(absoluteExpiresAt, "absoluteExpiresAt");
        this.rotatedAt = rotatedAt;
        this.revokedAt = revokedAt;
        this.revocationReason = revocationReason;
    }

    public boolean isActiveAt(Instant now) {
        return revokedAt == null
                && rotatedAt == null
                && now.isBefore(expiresAt)
                && now.isBefore(absoluteExpiresAt);
    }

    public boolean isRotated() {
        return rotatedAt != null;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public void markRotated(Instant now) {
        this.rotatedAt = now;
        this.lastUsedAt = now;
    }

    public void revoke(Instant now, String reason) {
        if (this.revokedAt == null) {
            this.revokedAt = now;
            this.revocationReason = reason;
        }
    }

    public UUID id() {
        return id;
    }

    public UUID accountId() {
        return accountId;
    }

    public UUID familyId() {
        return familyId;
    }

    public String refreshTokenHash() {
        return refreshTokenHash;
    }

    public SessionTransport transport() {
        return transport;
    }

    public String deviceLabel() {
        return deviceLabel;
    }

    public String userAgentMasked() {
        return userAgentMasked;
    }

    public String ipMasked() {
        return ipMasked;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant lastUsedAt() {
        return lastUsedAt;
    }

    public Instant expiresAt() {
        return expiresAt;
    }

    public Instant absoluteExpiresAt() {
        return absoluteExpiresAt;
    }

    public Instant rotatedAt() {
        return rotatedAt;
    }

    public Instant revokedAt() {
        return revokedAt;
    }

    public String revocationReason() {
        return revocationReason;
    }
}
