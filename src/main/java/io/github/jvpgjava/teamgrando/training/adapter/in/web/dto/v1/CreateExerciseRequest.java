package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseUnit;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateExerciseRequest(
        @NotBlank @Size(max = 140) String name,
        @NotBlank @Size(max = 80) String muscleGroup,
        @NotNull ExerciseModality modality,
        @NotNull ExerciseUnit unit,
        @NotBlank @Size(max = 2000) String instructions,
        @Size(max = 500) String accessibilityCaption,
        @Size(max = 200) String mediaSource,
        @Size(max = 120) String mediaLicense,
        UUID mediaAssetId,
        Boolean mediaRequired) {}
