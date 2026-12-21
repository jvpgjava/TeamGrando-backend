package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.health.domain.model.HealthShareableField;
import io.github.jvpgjava.teamgrando.health.domain.model.MeasurementSource;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

public record CreateMeasurementRequest(
        Instant takenAt,
        @Size(max = 64) String timezone,
        BigDecimal weightKg,
        BigDecimal heightCm,
        BigDecimal bodyFatPct,
        BigDecimal leanMassKg,
        BigDecimal waistCm,
        @Size(max = 64) String method,
        MeasurementSource source,
        Set<HealthShareableField> sharedFields,
        @Size(max = 500) String note) {}
