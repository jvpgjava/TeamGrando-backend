package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.math.BigDecimal;

public record FoodSnapshotResponse(
        String name,
        String brand,
        String source,
        String baseUnit,
        BigDecimal baseAmount,
        BigDecimal densityGPerMl,
        NutrientValuesDto baseNutrients) {}
