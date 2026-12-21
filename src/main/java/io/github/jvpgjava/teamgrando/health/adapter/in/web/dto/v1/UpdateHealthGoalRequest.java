package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalStatus;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdateHealthGoalRequest(
        @Size(max = 160) String title,
        BigDecimal privateTargetValue,
        Boolean clearTargetValue,
        @Size(max = 24) String unit,
        HealthGoalStatus status,
        LocalDate targetDate,
        Boolean clearTargetDate,
        @Size(max = 500) String note,
        Boolean clearNote) {}
