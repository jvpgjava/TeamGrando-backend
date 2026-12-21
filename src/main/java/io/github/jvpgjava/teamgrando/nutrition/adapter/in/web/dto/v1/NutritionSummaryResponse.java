package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record NutritionSummaryResponse(
        LocalDate date,
        int logCount,
        NutrientValuesDto totals,
        List<String> missingFields,
        boolean hasIncompleteData,
        boolean dietPlansEnabled,
        DietReferenceTotalsDto activeDietPlanReference) {

    public record DietReferenceTotalsDto(
            UUID dietPlanId,
            int version,
            String title,
            BigDecimal energyKcal,
            BigDecimal proteinG,
            BigDecimal carbsG,
            BigDecimal fatG,
            List<String> missingFields) {}
}
