package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record LabelScanResponse(
        UUID id,
        UUID studentId,
        UUID assetId,
        String status,
        String providerName,
        String parsedFoodName,
        String parsedBrand,
        String parsedBaseUnit,
        BigDecimal parsedBaseAmount,
        BigDecimal parsedDensityGPerMl,
        NutrientValuesDto parsedNutrients,
        BigDecimal confidence,
        UUID confirmedFoodId,
        Instant createdAt,
        Instant confirmedAt) {}
