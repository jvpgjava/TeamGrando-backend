package io.github.jvpgjava.teamgrando.nutrition.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Objects;

public record FoodSnapshot(
        String name,
        String brand,
        FoodSource source,
        ServingUnit baseUnit,
        BigDecimal baseAmount,
        BigDecimal densityGPerMl,
        NutrientValues baseNutrients) {

    public FoodSnapshot {
        if (name == null || name.isBlank()) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Nome do alimento é obrigatório.");
        }
        name = name.trim();
        if (name.length() > 160) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Nome do alimento excede o limite de 160 caracteres.");
        }
        if (brand != null) {
            brand = brand.trim();
            if (brand.isEmpty()) {
                brand = null;
            } else if (brand.length() > 120) {
                throw new NutritionException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Marca do alimento excede o limite de 120 caracteres.");
            }
        }
        Objects.requireNonNull(source, "source is required");
        Objects.requireNonNull(baseUnit, "baseUnit is required");
        if (baseAmount == null || baseAmount.signum() <= 0) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Quantidade base da porção deve ser maior que zero.");
        }
        if (densityGPerMl != null && densityGPerMl.signum() <= 0) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Densidade (g/ml) deve ser maior que zero quando informada.");
        }
        baseNutrients = baseNutrients != null ? baseNutrients : NutrientValues.ALL_UNKNOWN;
    }

    public NutrientValues calculateForServing(BigDecimal consumedAmount, ServingUnit consumedUnit) {
        if (consumedAmount == null || consumedAmount.signum() <= 0) {
            throw new NutritionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Quantidade consumida deve ser maior que zero.");
        }
        Objects.requireNonNull(consumedUnit, "consumedUnit is required");
        BigDecimal equivalentInBaseUnit = convertToBaseUnit(consumedAmount, consumedUnit);
        BigDecimal factor = equivalentInBaseUnit.divide(baseAmount, MathContext.DECIMAL128);
        return baseNutrients.scale(factor);
    }

    private BigDecimal convertToBaseUnit(BigDecimal consumedAmount, ServingUnit consumedUnit) {
        if (consumedUnit == baseUnit) {
            return consumedAmount;
        }
        if (consumedUnit == ServingUnit.MILLILITER && baseUnit == ServingUnit.GRAM) {
            if (densityGPerMl == null) {
                throw new NutritionException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Não é possível converter ml para g sem densidade conhecida.");
            }
            return consumedAmount.multiply(densityGPerMl, MathContext.DECIMAL128);
        }
        if (consumedUnit == ServingUnit.GRAM && baseUnit == ServingUnit.MILLILITER) {
            if (densityGPerMl == null) {
                throw new NutritionException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Não é possível converter g para ml sem densidade conhecida.");
            }
            return consumedAmount.divide(densityGPerMl, MathContext.DECIMAL128);
        }
        throw new NutritionException(
                ErrorCode.UNPROCESSABLE_ENTITY,
                "Unidade consumida "
                        + consumedUnit
                        + " é incompatível com a unidade base "
                        + baseUnit
                        + " do alimento.");
    }
}
