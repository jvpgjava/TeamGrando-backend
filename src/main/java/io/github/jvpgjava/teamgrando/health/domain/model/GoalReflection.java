package io.github.jvpgjava.teamgrando.health.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.health.domain.exception.HealthException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

public record GoalReflection(
        UUID id,
        UUID goalId,
        UUID studentId,
        LocalDate reflectionDate,
        String note,
        String moodTag,
        boolean requestNeutralCredit,
        UUID idempotencyKey,
        Instant createdAt) {

    public GoalReflection {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(goalId, "goalId is required");
        Objects.requireNonNull(studentId, "studentId is required");
        Objects.requireNonNull(reflectionDate, "reflectionDate is required");
        if (note == null || note.isBlank()) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Texto da reflexão é obrigatório.");
        }
        note = note.trim();
        if (note.length() > 1000) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Texto da reflexão excede o limite de 1000 caracteres.");
        }
        if (moodTag != null) {
            moodTag = moodTag.trim();
            if (moodTag.isEmpty()) {
                moodTag = null;
            } else if (moodTag.length() > 32) {
                throw new HealthException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Tag de estado excede o limite de 32 caracteres.");
            }
        }
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
    }

    public static GoalReflection create(
            UUID goalId,
            UUID studentId,
            LocalDate reflectionDate,
            String note,
            String moodTag,
            boolean requestNeutralCredit,
            UUID idempotencyKey,
            Instant now) {
        return new GoalReflection(
                UUID.randomUUID(),
                goalId,
                studentId,
                reflectionDate,
                note,
                moodTag,
                requestNeutralCredit,
                idempotencyKey,
                now);
    }
}
