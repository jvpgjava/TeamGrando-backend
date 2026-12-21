package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record HealthGoalResponse(
        UUID id,
        UUID studentId,
        String kind,
        String title,
        BigDecimal privateTargetValue,
        String unit,
        String status,
        LocalDate startDate,
        LocalDate targetDate,
        String note,
        BigDecimal latestMeasuredValue,
        LocalDate latestMeasurementDate,
        long reflectionCount,
        LocalDate lastReflectionDate,
        Instant createdAt,
        Instant updatedAt,
        long version) {}
