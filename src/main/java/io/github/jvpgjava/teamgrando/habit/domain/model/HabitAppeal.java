package io.github.jvpgjava.teamgrando.habit.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class HabitAppeal {

    private final UUID id;
    private final UUID checkinId;
    private final UUID reviewId;
    private final UUID studentId;
    private final String reason;
    private AppealStatus status;
    private String resolutionReason;
    private UUID resolvedBy;
    private final UUID openIdempotencyKey;
    private UUID resolveIdempotencyKey;
    private final Instant createdAt;
    private Instant resolvedAt;

    public HabitAppeal(
            UUID id,
            UUID checkinId,
            UUID reviewId,
            UUID studentId,
            String reason,
            AppealStatus status,
            String resolutionReason,
            UUID resolvedBy,
            UUID openIdempotencyKey,
            UUID resolveIdempotencyKey,
            Instant createdAt,
            Instant resolvedAt) {
        this.id = Objects.requireNonNull(id, "id is required");
        this.checkinId = Objects.requireNonNull(checkinId, "checkinId is required");
        this.reviewId = Objects.requireNonNull(reviewId, "reviewId is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.reason = validateReason(reason, "Motivo do recurso é obrigatório.");
        this.status = Objects.requireNonNull(status, "status is required");
        this.resolutionReason = resolutionReason;
        this.resolvedBy = resolvedBy;
        this.openIdempotencyKey =
                Objects.requireNonNull(openIdempotencyKey, "openIdempotencyKey is required");
        this.resolveIdempotencyKey = resolveIdempotencyKey;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.resolvedAt = resolvedAt;
    }

    public static HabitAppeal open(
            UUID checkinId,
            UUID reviewId,
            UUID studentId,
            String reason,
            UUID idempotencyKey,
            Instant now) {
        return new HabitAppeal(
                UUID.randomUUID(),
                checkinId,
                reviewId,
                studentId,
                reason,
                AppealStatus.OPEN,
                null,
                null,
                idempotencyKey,
                null,
                now,
                null);
    }

    public boolean resolve(
            AppealStatus decision,
            String resolutionReason,
            UUID resolverId,
            UUID idempotencyKey,
            Instant now) {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        if (this.status != AppealStatus.OPEN && idempotencyKey.equals(this.resolveIdempotencyKey)) {
            return false;
        }
        if (this.status != AppealStatus.OPEN) {
            throw new HabitException(
                    ErrorCode.CONFLICT, "Este recurso já foi encerrado anteriormente.");
        }
        if (decision != AppealStatus.UPHELD && decision != AppealStatus.DENIED) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Decisão do recurso deve ser UPHELD ou DENIED.");
        }
        String validatedReason =
                validateReason(
                        resolutionReason, "Justificativa da decisão do recurso é obrigatória.");
        UUID validatedResolver = Objects.requireNonNull(resolverId, "resolverId is required");
        Instant validatedNow = Objects.requireNonNull(now, "now is required");
        this.status = decision;
        this.resolutionReason = validatedReason;
        this.resolvedBy = validatedResolver;
        this.resolveIdempotencyKey = idempotencyKey;
        this.resolvedAt = validatedNow;
        return true;
    }

    private static String validateReason(String raw, String missingMsg) {
        if (raw == null || raw.isBlank()) {
            throw new HabitException(ErrorCode.UNPROCESSABLE_ENTITY, missingMsg);
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 500) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Texto excede o limite de 500 caracteres.");
        }
        return trimmed;
    }

    public UUID id() {
        return id;
    }

    public UUID checkinId() {
        return checkinId;
    }

    public UUID reviewId() {
        return reviewId;
    }

    public UUID studentId() {
        return studentId;
    }

    public String reason() {
        return reason;
    }

    public AppealStatus status() {
        return status;
    }

    public String resolutionReason() {
        return resolutionReason;
    }

    public UUID resolvedBy() {
        return resolvedBy;
    }

    public UUID openIdempotencyKey() {
        return openIdempotencyKey;
    }

    public UUID resolveIdempotencyKey() {
        return resolveIdempotencyKey;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant resolvedAt() {
        return resolvedAt;
    }
}
