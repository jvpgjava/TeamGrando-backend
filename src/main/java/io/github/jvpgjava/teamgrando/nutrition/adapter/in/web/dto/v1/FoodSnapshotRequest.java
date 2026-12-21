package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record FoodSnapshotRequest(
        @NotBlank @Size(max = 160) String name,
        @Size(max = 120) String brand,
        @NotNull ServingUnit baseUnit,
        @NotNull BigDecimal baseAmount,
        BigDecimal densityGPerMl,
        NutrientValuesDto baseNutrients) {}
