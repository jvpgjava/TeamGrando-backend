package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.math.BigDecimal;

public record NutrientValuesDto(
        BigDecimal energyKcal,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        BigDecimal fiberG,
        BigDecimal sodiumMg) {}
