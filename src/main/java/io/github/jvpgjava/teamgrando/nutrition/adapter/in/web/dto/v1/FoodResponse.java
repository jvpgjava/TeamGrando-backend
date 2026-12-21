package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record FoodResponse(
        UUID id,
        String code,
        String name,
        String brand,
        String source,
        String baseUnit,
        BigDecimal baseAmount,
        BigDecimal densityGPerMl,
        NutrientValuesDto baseNutrients,
        Instant createdAt,
        Instant updatedAt) {}
