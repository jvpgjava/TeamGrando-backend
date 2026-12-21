package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.util.UUID;

public record DietItemResponse(
        UUID id,
        int ordinal,
        String mealSlot,
        String foodName,
        BigDecimal amount,
        String unit,
        BigDecimal energyKcal,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        String notes) {}
