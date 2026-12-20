package io.github.jvpgjava.teamgrando.progression.domain.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record ExerciseProgressionReport(
        UUID exerciseId,
        String exerciseName,
        String modality,
        int sampleCount,
        int validSetsTotal,
        int missingLoadSetsTotal,
        List<SessionSeriesPoint> series,
        ProgressionComparison latestComparison,
        PersonalRecords personalRecords) {

    public record SessionSeriesPoint(
            UUID sessionId,
            LocalDate date,
            int validSets,
            int missingLoadSets,
            BigDecimal volumeKg,
            BigDecimal topLoadKg,
            Integer topLoadReps,
            Integer maxReps,
            BigDecimal maxRepsLoadKg,
            Integer maxDurationSeconds) {}

    public record ProgressionComparison(
            ComparisonStatus status,
            LocalDate baselineDate,
            LocalDate currentDate,
            BigDecimal loadDeltaKg,
            Integer repsDelta,
            Integer durationDeltaSeconds,
            BigDecimal volumeDeltaKg,
            String summary) {}

    public record PersonalRecords(
            BigDecimal heaviestLoadKg,
            Integer heaviestLoadReps,
            LocalDate heaviestLoadDate,
            Integer maxReps,
            BigDecimal maxRepsLoadKg,
            LocalDate maxRepsDate,
            BigDecimal bestSessionVolumeKg,
            LocalDate bestSessionVolumeDate,
            Integer maxDurationSeconds,
            LocalDate maxDurationDate) {}
}
