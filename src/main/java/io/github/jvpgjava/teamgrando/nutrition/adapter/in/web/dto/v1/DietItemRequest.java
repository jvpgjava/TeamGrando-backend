package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealSlot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record DietItemRequest(
        @Min(1) int ordinal,
        @NotNull MealSlot mealSlot,
        @NotBlank @Size(max = 160) String foodName,
        @NotNull BigDecimal amount,
        @NotNull ServingUnit unit,
        BigDecimal energyKcal,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        @Size(max = 400) String notes) {}
