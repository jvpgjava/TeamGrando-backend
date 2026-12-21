package io.github.jvpgjava.teamgrando.nutrition.application.port.out;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScanStatus;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutrientValues;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import java.math.BigDecimal;
import java.util.UUID;

public interface LabelScanPort {

    ScanOutcome analyzeLabel(UUID assetId, String mimeType);

    record ScanOutcome(
            LabelScanStatus status,
            String providerName,
            String parsedFoodName,
            String parsedBrand,
            ServingUnit parsedBaseUnit,
            BigDecimal parsedBaseAmount,
            BigDecimal parsedDensityGPerMl,
            NutrientValues parsedNutrients,
            BigDecimal confidence) {

        public static ScanOutcome manualRequired(String providerName) {
            return new ScanOutcome(
                    LabelScanStatus.MANUAL_REQUIRED,
                    providerName,
                    null,
                    null,
                    null,
                    null,
                    null,
                    NutrientValues.ALL_UNKNOWN,
                    null);
        }
    }
}
