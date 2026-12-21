package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record CreateHealthGoalRequest(
        @NotNull HealthGoalKind kind,
        @NotBlank @Size(max = 160) String title,
        BigDecimal privateTargetValue,
        @Size(max = 24) String unit,
        LocalDate startDate,
        LocalDate targetDate,
        @Size(max = 500) String note) {}
