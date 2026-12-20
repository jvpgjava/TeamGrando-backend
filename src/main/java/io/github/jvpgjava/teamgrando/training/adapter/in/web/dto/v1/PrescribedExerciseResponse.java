package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.util.UUID;

public record PrescribedExerciseResponse(
        UUID id,
        UUID exerciseId,
        String exerciseName,
        String muscleGroup,
        String modality,
        String unit,
        UUID mediaAssetId,
        boolean exerciseArchived,
        int ordinal,
        int targetSets,
        Integer repMin,
        Integer repMax,
        Integer durationSeconds,
        Integer restSeconds,
        String loadHint,
        String notes) {}
