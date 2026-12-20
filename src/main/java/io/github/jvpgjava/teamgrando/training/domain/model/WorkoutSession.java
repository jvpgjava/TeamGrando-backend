package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class WorkoutSession {

    private final UUID id;
    private final UUID studentId;
    private final UUID assignmentId;
    private final UUID planVersionId;
    private final UUID planDayId;
    private WorkoutSessionStatus status;
    private final Instant startedAt;
    private Instant finishedAt;
    private final UUID clientId;
    private final UUID startIdempotencyKey;
    private UUID closeIdempotencyKey;
    private String cancelReason;
    private String notes;
    private int revision;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public WorkoutSession(
            UUID id,
            UUID studentId,
            UUID assignmentId,
            UUID planVersionId,
            UUID planDayId,
            WorkoutSessionStatus status,
            Instant startedAt,
            Instant finishedAt,
            UUID clientId,
            UUID startIdempotencyKey,
            UUID closeIdempotencyKey,
            String cancelReason,
            String notes,
            int revision,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.assignmentId = Objects.requireNonNull(assignmentId, "assignmentId is required");
        this.planVersionId = Objects.requireNonNull(planVersionId, "planVersionId is required");
        this.planDayId = Objects.requireNonNull(planDayId, "planDayId is required");
        this.status = Objects.requireNonNull(status, "status is required");
        this.startedAt = Objects.requireNonNull(startedAt, "startedAt is required");
        if (finishedAt != null && finishedAt.isBefore(startedAt)) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Horário de término não pode ser anterior ao início da sessão.");
        }
        this.finishedAt = finishedAt;
        this.clientId = Objects.requireNonNull(clientId, "clientId is required");
        this.startIdempotencyKey = startIdempotencyKey;
        this.closeIdempotencyKey = closeIdempotencyKey;
        this.cancelReason = normalizeOptional(cancelReason, 500, "cancelReason");
        this.notes = normalizeOptional(notes, 1000, "notes");
        if (revision < 1) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Revisão da sessão deve ser >= 1.");
        }
        this.revision = revision;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static WorkoutSession start(
            UUID studentId,
            UUID assignmentId,
            UUID planVersionId,
            UUID planDayId,
            Instant startedAt,
            UUID clientId,
            UUID startIdempotencyKey,
            String notes,
            Instant now) {
        Instant effectiveStartedAt = startedAt != null ? startedAt : now;
        return new WorkoutSession(
                UUID.randomUUID(),
                studentId,
                assignmentId,
                planVersionId,
                planDayId,
                WorkoutSessionStatus.IN_PROGRESS,
                effectiveStartedAt,
                null,
                clientId,
                startIdempotencyKey,
                null,
                null,
                notes,
                1,
                now,
                now,
                0L);
    }

    public void ensureEditable() {
        if (this.status != WorkoutSessionStatus.IN_PROGRESS) {
            throw new TrainingException(
                    ErrorCode.CONFLICT,
                    "Sessão finalizada ou cancelada não permite edição direta de séries; use o"
                            + " endpoint de correções auditadas.");
        }
    }

    public boolean complete(Instant finishedAt, String notes, UUID idempotencyKey, Instant now) {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        if (this.status == WorkoutSessionStatus.COMPLETED
                && idempotencyKey.equals(this.closeIdempotencyKey)) {
            return false;
        }
        if (this.status != WorkoutSessionStatus.IN_PROGRESS) {
            throw new TrainingException(
                    ErrorCode.CONFLICT, "Somente sessões em andamento podem ser concluídas.");
        }
        Instant effectiveFinished = finishedAt != null ? finishedAt : now;
        if (effectiveFinished.isBefore(this.startedAt)) {
            effectiveFinished = this.startedAt;
        }
        this.status = WorkoutSessionStatus.COMPLETED;
        this.finishedAt = effectiveFinished;
        this.closeIdempotencyKey = idempotencyKey;
        if (notes != null) {
            this.notes = normalizeOptional(notes, 1000, "notes");
        }
        this.updatedAt = now;
        return true;
    }

    public boolean cancel(String reason, UUID idempotencyKey, Instant now) {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        if (this.status == WorkoutSessionStatus.CANCELED
                && idempotencyKey.equals(this.closeIdempotencyKey)) {
            return false;
        }
        if (this.status != WorkoutSessionStatus.IN_PROGRESS) {
            throw new TrainingException(
                    ErrorCode.CONFLICT, "Somente sessões em andamento podem ser canceladas.");
        }
        this.status = WorkoutSessionStatus.CANCELED;
        this.finishedAt = now.isBefore(this.startedAt) ? this.startedAt : now;
        this.closeIdempotencyKey = idempotencyKey;
        this.cancelReason = normalizeOptional(reason, 500, "reason");
        this.updatedAt = now;
        return true;
    }

    public int nextCorrectionRevision(Instant now) {
        if (this.status != WorkoutSessionStatus.COMPLETED) {
            throw new TrainingException(
                    ErrorCode.CONFLICT,
                    "Correções pós-fechamento só podem ser registradas em sessões concluídas.");
        }
        this.revision = this.revision + 1;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
        return this.revision;
    }

    private static String normalizeOptional(String raw, int maxLen, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLen) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Campo " + field + " excede o tamanho máximo de " + maxLen + " caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public UUID studentId() {
        return studentId;
    }

    public UUID assignmentId() {
        return assignmentId;
    }

    public UUID planVersionId() {
        return planVersionId;
    }

    public UUID planDayId() {
        return planDayId;
    }

    public WorkoutSessionStatus status() {
        return status;
    }

    public Instant startedAt() {
        return startedAt;
    }

    public Instant finishedAt() {
        return finishedAt;
    }

    public UUID clientId() {
        return clientId;
    }

    public UUID startIdempotencyKey() {
        return startIdempotencyKey;
    }

    public UUID closeIdempotencyKey() {
        return closeIdempotencyKey;
    }

    public String cancelReason() {
        return cancelReason;
    }

    public String notes() {
        return notes;
    }

    public int revision() {
        return revision;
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
