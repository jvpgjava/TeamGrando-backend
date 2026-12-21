package io.github.jvpgjava.teamgrando.nutrition.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

public record NutrientValues(
        BigDecimal energyKcal,
        BigDecimal proteinG,
        BigDecimal carbsG,
        BigDecimal fatG,
        BigDecimal fiberG,
        BigDecimal sodiumMg) {

    public static final NutrientValues ALL_UNKNOWN =
            new NutrientValues(null, null, null, null, null, null);

    public NutrientValues {
        validateNonNegative(energyKcal, "energyKcal");
        validateNonNegative(proteinG, "proteinG");
        validateNonNegative(carbsG, "carbsG");
        validateNonNegative(fatG, "fatG");
        validateNonNegative(fiberG, "fiberG");
        validateNonNegative(sodiumMg, "sodiumMg");
    }

    public NutrientValues scale(BigDecimal factor) {
        return new NutrientValues(
                scaleField(energyKcal, factor),
                scaleField(proteinG, factor),
                scaleField(carbsG, factor),
                scaleField(fatG, factor),
                scaleField(fiberG, factor),
                scaleField(sodiumMg, factor));
    }

    public List<String> missingFieldNames() {
        List<String> missing = new ArrayList<>();
        if (energyKcal == null) {
            missing.add("energyKcal");
        }
        if (proteinG == null) {
            missing.add("proteinG");
        }
        if (carbsG == null) {
            missing.add("carbsG");
        }
        if (fatG == null) {
            missing.add("fatG");
        }
        if (fiberG == null) {
            missing.add("fiberG");
        }
        if (sodiumMg == null) {
            missing.add("sodiumMg");
        }
        return List.copyOf(missing);
    }

    public boolean hasAnyKnownValue() {
        return energyKcal != null
                || proteinG != null
                || carbsG != null
                || fatG != null
                || fiberG != null
                || sodiumMg != null;
    }

    private static BigDecimal scaleField(BigDecimal baseValue, BigDecimal factor) {
        if (baseValue == null) {
            return null;
        }
        return baseValue.multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }

    private static void validateNonNegative(BigDecimal value, String field) {
        if (value != null && value.signum() < 0) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Valor nutricional não pode ser negativo: " + field + ".");
        }
    }
}
