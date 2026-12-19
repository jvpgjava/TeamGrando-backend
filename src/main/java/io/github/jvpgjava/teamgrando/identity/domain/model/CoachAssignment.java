package io.github.jvpgjava.teamgrando.identity.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.identity.domain.exception.IdentityException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class CoachAssignment {

    private final UUID id;
    private final UUID coachId;
    private final UUID studentId;
    private final Instant validFrom;
    private final Instant validTo;
    private Instant revokedAt;
    private final UUID createdBy;
    private final Instant createdAt;

    public CoachAssignment(
            UUID id,
            UUID coachId,
            UUID studentId,
            Instant validFrom,
            Instant validTo,
            Instant revokedAt,
            UUID createdBy,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.coachId = Objects.requireNonNull(coachId, "coachId");
        this.studentId = Objects.requireNonNull(studentId, "studentId");
        if (coachId.equals(studentId)) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Coach não pode ser vinculado como aluno de si mesmo.");
        }
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom");
        if (validTo != null && !validTo.isAfter(validFrom)) {
            throw new IdentityException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Data final de vigência deve ser posterior à data inicial.");
        }
        this.validTo = validTo;
        this.revokedAt = revokedAt;
        this.createdBy = Objects.requireNonNull(createdBy, "createdBy");
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public boolean isActiveAt(Instant now) {
        if (revokedAt != null) {
            return false;
        }
        if (now.isBefore(validFrom)) {
            return false;
        }
        return validTo == null || now.isBefore(validTo);
    }

    public void revoke(Instant now) {
        if (this.revokedAt == null) {
            this.revokedAt = now;
        }
    }

    public UUID id() {
        return id;
    }

    public UUID coachId() {
        return coachId;
    }

    public UUID studentId() {
        return studentId;
    }

    public Instant validFrom() {
        return validFrom;
    }

    public Instant validTo() {
        return validTo;
    }

    public Instant revokedAt() {
        return revokedAt;
    }

    public UUID createdBy() {
        return createdBy;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
