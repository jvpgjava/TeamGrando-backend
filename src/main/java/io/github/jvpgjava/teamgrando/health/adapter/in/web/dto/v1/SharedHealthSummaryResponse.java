package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record SharedHealthSummaryResponse(
        UUID studentId,
        LocalDate from,
        LocalDate to,
        int sampleCount,
        List<String> authorizedFieldsPresent,
        List<SharedMeasurementPointDto> points) {

    public record SharedMeasurementPointDto(
            UUID measurementId,
            LocalDate localDate,
            Instant takenAt,
            String method,
            String source,
            List<String> sharedFields,
            BigDecimal weightKg,
            BigDecimal heightCm,
            BigDecimal bodyFatPct,
            BigDecimal leanMassKg,
            BigDecimal waistCm) {}
}
