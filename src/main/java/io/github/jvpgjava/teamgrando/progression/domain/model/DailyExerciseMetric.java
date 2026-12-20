package io.github.jvpgjava.teamgrando.progression.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record DailyExerciseMetric(
        UUID studentId,
        UUID exerciseId,
        LocalDate metricDate,
        String modality,
        int completedSessions,
        int validSets,
        int missingLoadSets,
        BigDecimal volumeKg,
        BigDecimal bestLoadKg,
        Integer bestLoadReps,
        Integer bestReps,
        BigDecimal bestRepsLoadKg,
        Integer bestDurationSeconds) {}
