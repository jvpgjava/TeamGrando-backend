package io.github.jvpgjava.teamgrando.identity.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class MfaFactor {

    private final UUID id;
    private final UUID accountId;
    private String secretEncrypted;
    private MfaFactorStatus status;
    private final Instant enrolledAt;
    private Instant verifiedAt;
    private Long lastUsedStep;

    public MfaFactor(
            UUID id,
            UUID accountId,
            String secretEncrypted,
            MfaFactorStatus status,
            Instant enrolledAt,
            Instant verifiedAt,
            Long lastUsedStep) {
        this.id = Objects.requireNonNull(id, "id");
        this.accountId = Objects.requireNonNull(accountId, "accountId");
        this.secretEncrypted = Objects.requireNonNull(secretEncrypted, "secretEncrypted");
        this.status = Objects.requireNonNull(status, "status");
        this.enrolledAt = Objects.requireNonNull(enrolledAt, "enrolledAt");
        this.verifiedAt = verifiedAt;
        this.lastUsedStep = lastUsedStep;
    }

    public boolean isActive() {
        return status == MfaFactorStatus.ACTIVE;
    }

    public void activate(Instant now, long step) {
        this.status = MfaFactorStatus.ACTIVE;
        this.verifiedAt = now;
        this.lastUsedStep = step;
    }

    public void recordOtpStepUsed(long step) {
        if (lastUsedStep != null && step <= lastUsedStep) {
            throw new IdentityException(
                    ErrorCode.INVALID_CREDENTIALS,
                    "Código MFA já utilizado; aguarde o próximo ciclo.");
        }
        this.lastUsedStep = step;
    }

    public void resetPendingSecret(String newSecretEncrypted) {
        this.secretEncrypted = Objects.requireNonNull(newSecretEncrypted, "newSecretEncrypted");
        this.status = MfaFactorStatus.PENDING;
        this.verifiedAt = null;
        this.lastUsedStep = null;
    }

    public UUID id() {
        return id;
    }

    public UUID accountId() {
        return accountId;
    }

    public String secretEncrypted() {
        return secretEncrypted;
    }

    public MfaFactorStatus status() {
        return status;
    }

    public Instant enrolledAt() {
        return enrolledAt;
    }

    public Instant verifiedAt() {
        return verifiedAt;
    }

    public Long lastUsedStep() {
        return lastUsedStep;
    }
}
