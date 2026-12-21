package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record ConfirmLabelScanRequest(
        @NotBlank @Size(max = 160) String foodName,
        @Size(max = 120) String brand,
        @NotNull ServingUnit baseUnit,
        @NotNull BigDecimal baseAmount,
        BigDecimal densityGPerMl,
        @Valid NutrientValuesDto confirmedFields) {}
