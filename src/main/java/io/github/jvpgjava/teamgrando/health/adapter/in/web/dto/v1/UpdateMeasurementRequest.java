package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.health.domain.model.HealthShareableField;
import io.github.jvpgjava.teamgrando.health.domain.model.MeasurementSource;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Set;

public record UpdateMeasurementRequest(
        Instant takenAt,
        BigDecimal weightKg,
        Boolean clearWeightKg,
        BigDecimal heightCm,
        Boolean clearHeightCm,
        BigDecimal bodyFatPct,
        Boolean clearBodyFatPct,
        BigDecimal leanMassKg,
        Boolean clearLeanMassKg,
        BigDecimal waistCm,
        Boolean clearWaistCm,
        @Size(max = 64) String method,
        MeasurementSource source,
        Set<HealthShareableField> sharedFields,
        @Size(max = 500) String note,
        Boolean clearNote) {}
