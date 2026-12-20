package io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1;

import java.util.List;
import java.util.UUID;

public record ExerciseProgressionResponse(
        UUID exerciseId,
        String exerciseName,
        String modality,
        int sampleCount,
        int validSetsTotal,
        int missingLoadSetsTotal,
        List<ProgressionSeriesPointResponse> series,
        ProgressionComparisonResponse latestComparison,
        PersonalRecordsResponse personalRecords) {}
