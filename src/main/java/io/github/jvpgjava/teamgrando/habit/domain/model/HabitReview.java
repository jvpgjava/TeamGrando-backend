package io.github.jvpgjava.teamgrando.habit.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record HabitReview(
        UUID id,
        UUID checkinId,
        UUID reviewerId,
        ReviewDecision decision,
        String reason,
        UUID idempotencyKey,
        Instant createdAt) {

    public HabitReview {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(checkinId, "checkinId is required");
        Objects.requireNonNull(reviewerId, "reviewerId is required");
        Objects.requireNonNull(decision, "decision is required");
        if (reason == null || reason.isBlank()) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Motivo da revisão é obrigatório.");
        }
        reason = reason.trim();
        if (reason.length() > 500) {
            throw new HabitException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Motivo da revisão excede o limite de 500 caracteres.");
        }
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
    }
}
