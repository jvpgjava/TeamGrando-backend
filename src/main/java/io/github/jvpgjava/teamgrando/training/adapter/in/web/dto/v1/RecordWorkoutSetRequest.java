package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.training.domain.model.LoadMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record RecordWorkoutSetRequest(
        @NotNull UUID prescribedExerciseId,
        int ordinal,
        Integer reps,
        BigDecimal loadKg,
        LoadMode loadMode,
        Integer durationSeconds,
        BigDecimal rpe,
        Boolean warmup,
        Boolean skipped,
        @Size(max = 300) String skipReason,
        @Size(max = 500) String note,
        @NotNull UUID clientId) {}
