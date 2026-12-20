package io.github.jvpgjava.teamgrando.training.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record WorkoutCorrection(
        UUID id,
        UUID sessionId,
        UUID actorAccountId,
        int revision,
        String reason,
        UUID idempotencyKey,
        String changesJson,
        Instant createdAt) {

    public WorkoutCorrection {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(sessionId, "sessionId is required");
        Objects.requireNonNull(actorAccountId, "actorAccountId is required");
        if (revision < 2) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Revisão de correção deve ser maior ou igual a 2.");
        }
        if (reason == null || reason.isBlank()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Motivo da correção pós-fechamento é obrigatório.");
        }
        reason = reason.trim();
        if (reason.length() > 500) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Motivo da correção excede o limite de 500 caracteres.");
        }
        Objects.requireNonNull(idempotencyKey, "idempotencyKey is required");
        if (changesJson == null || changesJson.isBlank()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Resumo estruturado das correções é obrigatório.");
        }
        Objects.requireNonNull(createdAt, "createdAt is required");
    }
}
