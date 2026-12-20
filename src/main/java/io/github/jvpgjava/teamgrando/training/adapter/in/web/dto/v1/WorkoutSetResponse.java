package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record WorkoutSetResponse(
        UUID id,
        UUID sessionId,
        UUID prescribedExerciseId,
        UUID exerciseId,
        int ordinal,
        Integer reps,
        BigDecimal loadKg,
        BigDecimal normalizedTotalLoadKg,
        String loadMode,
        Integer durationSeconds,
        BigDecimal rpe,
        boolean warmup,
        boolean skipped,
        String skipReason,
        String note,
        UUID clientId,
        Instant createdAt,
        Instant updatedAt,
        long version) {}
