package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealSlot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record UpdateMealLogRequest(
        LocalDate date,
        MealSlot mealSlot,
        BigDecimal amount,
        ServingUnit unit,
        @Size(max = 500) String note,
        Boolean clearNote) {}
