package io.github.jvpgjava.teamgrando.nutrition.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

public record DietItem(
        UUID id,
        int ordinal,
        MealSlot mealSlot,
        String foodName,
        BigDecimal amount,
        ServingUnit unit,
        BigDecimal energyKcal,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        String notes) {

    public DietItem {
        Objects.requireNonNull(id, "id is required");
        if (ordinal < 1) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Ordem do item da dieta deve ser >= 1.");
        }
        Objects.requireNonNull(mealSlot, "mealSlot is required");
        if (foodName == null || foodName.isBlank()) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Nome do alimento no plano é obrigatório.");
        }
        foodName = foodName.trim();
        if (foodName.length() > 160) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Nome do alimento no plano excede o limite de 160 caracteres.");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Quantidade do item deve ser maior que zero.");
        }
        Objects.requireNonNull(unit, "unit is required");
        validateNonNegative(energyKcal, "energyKcal");
        validateNonNegative(proteinG, "proteinG");
        validateNonNegative(carbsG, "carbsG");
        validateNonNegative(fatG, "fatG");
        if (notes != null) {
            notes = notes.trim();
            if (notes.isEmpty()) {
                notes = null;
            } else if (notes.length() > 400) {
                throw new NutritionException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Observação do item excede o limite de 400 caracteres.");
            }
        }
    }

    private static void validateNonNegative(BigDecimal value, String field) {
        if (value != null && value.signum() < 0) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Valor nutricional não pode ser negativo: " + field + ".");
        }
    }
}
