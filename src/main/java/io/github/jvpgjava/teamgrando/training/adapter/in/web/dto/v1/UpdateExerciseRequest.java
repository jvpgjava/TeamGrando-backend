package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseUnit;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record UpdateExerciseRequest(
        @Size(max = 140) String name,
        @Size(max = 80) String muscleGroup,
        ExerciseModality modality,
        ExerciseUnit unit,
        @Size(max = 2000) String instructions,
        @Size(max = 500) String accessibilityCaption,
        @Size(max = 200) String mediaSource,
        @Size(max = 120) String mediaLicense,
        UUID mediaAssetId,
        Boolean clearMediaAsset,
        Boolean mediaRequired,
        Boolean archived) {}
