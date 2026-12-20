package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public final class TrainingAssignment {

    private final UUID id;
    private final UUID studentId;
    private final UUID coachId;
    private final UUID planVersionId;
    private AssignmentStatus status;
    private LocalDate validFrom;
    private LocalDate validTo;
    private String notes;
    private final UUID idempotencyKey;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public TrainingAssignment(
            UUID id,
            UUID studentId,
            UUID coachId,
            UUID planVersionId,
            AssignmentStatus status,
            LocalDate validFrom,
            LocalDate validTo,
            String notes,
            UUID idempotencyKey,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.coachId = Objects.requireNonNull(coachId, "coachId is required");
        this.planVersionId = Objects.requireNonNull(planVersionId, "planVersionId is required");
        this.status = Objects.requireNonNull(status, "status is required");
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom is required");
        validateDateRange(validFrom, validTo);
        this.validTo = validTo;
        this.notes = normalizeNotes(notes);
        this.idempotencyKey = idempotencyKey;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static TrainingAssignment create(
            UUID studentId,
            UUID coachId,
            UUID planVersionId,
            LocalDate validFrom,
            LocalDate validTo,
            String notes,
            UUID idempotencyKey,
            Instant now) {
        return new TrainingAssignment(
                UUID.randomUUID(),
                studentId,
                coachId,
                planVersionId,
                AssignmentStatus.ACTIVE,
                validFrom,
                validTo,
                notes,
                idempotencyKey,
                now,
                now,
                0L);
    }

    public boolean overlaps(LocalDate otherFrom, LocalDate otherTo) {
        if (this.status != AssignmentStatus.ACTIVE) {
            return false;
        }
        boolean endsBeforeOtherStarts = this.validTo != null && this.validTo.isBefore(otherFrom);
        boolean startsAfterOtherEnds = otherTo != null && this.validFrom.isAfter(otherTo);
        return !endsBeforeOtherStarts && !startsAfterOtherEnds;
    }

    public void supersede(Instant now) {
        if (this.status == AssignmentStatus.ACTIVE) {
            this.status = AssignmentStatus.SUPERSEDED;
            this.updatedAt = Objects.requireNonNull(now, "now is required");
        }
    }

    public void update(
            LocalDate newValidFrom,
            LocalDate newValidTo,
            boolean clearValidTo,
            AssignmentStatus newStatus,
            String newNotes,
            Instant now) {
        LocalDate effectiveFrom = newValidFrom != null ? newValidFrom : this.validFrom;
        LocalDate effectiveTo =
                clearValidTo ? null : (newValidTo != null ? newValidTo : this.validTo);
        validateDateRange(effectiveFrom, effectiveTo);

        if (newStatus != null && newStatus != this.status) {
            if (this.status == AssignmentStatus.REVOKED && newStatus == AssignmentStatus.ACTIVE) {
                throw new TrainingException(
                        ErrorCode.CONFLICT,
                        "Atribuição revogada não pode ser reativada diretamente; crie uma nova"
                                + " atribuição.");
            }
            this.status = newStatus;
        }
        this.validFrom = effectiveFrom;
        this.validTo = effectiveTo;
        if (newNotes != null) {
            this.notes = normalizeNotes(newNotes);
        }
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    private static void validateDateRange(LocalDate from, LocalDate to) {
        if (to != null && to.isBefore(from)) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Vigência inválida: validTo não pode ser anterior a validFrom.");
        }
    }

    private static String normalizeNotes(String notes) {
        if (notes == null || notes.isBlank()) {
            return null;
        }
        String trimmed = notes.trim();
        if (trimmed.length() > 500) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Notas da atribuição excedem o limite de 500 caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public UUID studentId() {
        return studentId;
    }

    public UUID coachId() {
        return coachId;
    }

    public UUID planVersionId() {
        return planVersionId;
    }

    public AssignmentStatus status() {
        return status;
    }

    public LocalDate validFrom() {
        return validFrom;
    }

    public LocalDate validTo() {
        return validTo;
    }

    public String notes() {
        return notes;
    }

    public UUID idempotencyKey() {
        return idempotencyKey;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
