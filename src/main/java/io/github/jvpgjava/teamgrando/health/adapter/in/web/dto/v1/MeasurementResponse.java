package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MeasurementResponse(
        UUID id,
        UUID studentId,
        Instant takenAt,
        LocalDate localDate,
        String timezone,
        BigDecimal weightKg,
        BigDecimal heightCm,
        BigDecimal bodyFatPct,
        BigDecimal leanMassKg,
        BigDecimal waistCm,
        String method,
        String source,
        List<String> sharedFields,
        String note,
        Instant createdAt,
        Instant updatedAt,
        long version) {}
