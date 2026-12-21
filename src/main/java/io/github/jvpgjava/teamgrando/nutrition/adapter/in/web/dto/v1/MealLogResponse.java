package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record MealLogResponse(
        UUID id,
        UUID studentId,
        LocalDate date,
        String timezone,
        String mealSlot,
        UUID foodId,
        FoodSnapshotResponse foodSnapshot,
        BigDecimal amount,
        String unit,
        NutrientValuesDto calculatedNutrients,
        List<String> missingFields,
        String note,
        boolean voluntaryReflection,
        Instant createdAt,
        Instant updatedAt,
        long version) {}
