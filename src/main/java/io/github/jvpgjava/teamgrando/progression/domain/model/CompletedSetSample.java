package io.github.jvpgjava.teamgrando.progression.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CompletedSetSample(
        UUID sessionId,
        UUID exerciseId,
        String exerciseName,
        String modality,
        Instant finishedAt,
        LocalDate metricDate,
        Integer reps,
        BigDecimal normalizedLoadKg,
        Integer durationSeconds,
        boolean warmup,
        boolean skipped) {

    public boolean isEligibleForMetrics() {
        return !warmup && !skipped;
    }
}
