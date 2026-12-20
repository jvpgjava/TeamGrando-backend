package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record PrescribedExerciseRequest(
        @NotNull UUID exerciseId,
        int ordinal,
        int targetSets,
        Integer repMin,
        Integer repMax,
        Integer durationSeconds,
        Integer restSeconds,
        @Size(max = 120) String loadHint,
        @Size(max = 500) String notes) {}
