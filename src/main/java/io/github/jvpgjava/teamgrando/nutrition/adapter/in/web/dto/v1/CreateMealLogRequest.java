package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealSlot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record CreateMealLogRequest(
        LocalDate date,
        @Size(max = 64) String timezone,
        MealSlot mealSlot,
        UUID foodId,
        @Valid FoodSnapshotRequest foodSnapshot,
        @NotNull BigDecimal amount,
        @NotNull ServingUnit unit,
        @Size(max = 500) String note,
        Boolean voluntaryReflection) {}
