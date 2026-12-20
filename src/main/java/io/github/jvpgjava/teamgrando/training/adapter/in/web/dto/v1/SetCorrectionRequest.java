package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.training.domain.model.LoadMode;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;

public record SetCorrectionRequest(
        @NotNull UUID setId,
        Integer reps,
        Boolean clearReps,
        BigDecimal loadKg,
        Boolean clearLoadKg,
        LoadMode loadMode,
        Integer durationSeconds,
        Boolean clearDurationSeconds,
        BigDecimal rpe,
        Boolean clearRpe,
        Boolean warmup,
        Boolean skipped,
        @Size(max = 300) String skipReason,
        @Size(max = 500) String note,
        Boolean deleteSet) {}
