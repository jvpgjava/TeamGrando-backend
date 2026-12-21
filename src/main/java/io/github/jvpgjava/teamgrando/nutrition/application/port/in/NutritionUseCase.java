package io.github.jvpgjava.teamgrando.nutrition.application.port.in;

import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSnapshot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealLog;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealSlot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutrientValues;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutritionFood;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.ServingUnit;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface NutritionUseCase {

    FoodPageResult searchFoods(SearchFoodsQuery query);

    MealLogPageResult listMyMealLogs(ListMealLogsQuery query);

    MealLog createMealLog(CreateMealLogCommand command);

    MealLog updateMealLog(UpdateMealLogCommand command);

    void deleteMealLog(DeleteMealLogCommand command);

    NutritionSummaryView getMyNutritionSummary(UUID studentId, LocalDate date);

    LabelScan createLabelScan(CreateLabelScanCommand command);

    LabelScan getMyLabelScan(UUID studentId, UUID scanId);

    ConfirmLabelScanResult confirmLabelScan(ConfirmLabelScanCommand command);

    DietPlansView listMyDietPlans(UUID studentId);

    DietPlan createDietPlanDraft(CreateDietPlanCommand command);

    DietPlan publishDietPlan(PublishDietPlanCommand command);

    record Actor(UUID actorId, Set<String> roles, boolean mfaEnrollmentRequired) {}

    record SearchFoodsQuery(UUID requesterId, String query, String cursor, int limit) {}

    record FoodPageResult(List<NutritionFood> items, String nextCursor, boolean hasMore) {}

    record ListMealLogsQuery(
            UUID studentId, LocalDate fromDate, LocalDate toDate, String cursor, int limit) {}

    record MealLogPageResult(List<MealLog> items, String nextCursor, boolean hasMore) {}

    record CreateMealLogCommand(
            UUID studentId,
            LocalDate localDate,
            String timezone,
            MealSlot mealSlot,
            UUID foodId,
            FoodSnapshot manualSnapshot,
            BigDecimal consumedAmount,
            ServingUnit consumedUnit,
            String note,
            boolean voluntaryReflection,
            String traceId) {}

    record UpdateMealLogCommand(
            UUID studentId,
            UUID mealLogId,
            LocalDate localDate,
            MealSlot mealSlot,
            BigDecimal consumedAmount,
            ServingUnit consumedUnit,
            String note,
            boolean clearNote,
            long expectedVersion,
            String traceId) {}

    record DeleteMealLogCommand(
            UUID studentId, UUID mealLogId, long expectedVersion, String traceId) {}

    record DietReferenceTotals(
            UUID dietPlanId,
            int versionNumber,
            String title,
            BigDecimal energyKcal,
            BigDecimal proteinG,
            BigDecimal carbsG,
            BigDecimal fatG,
            List<String> missingFields) {}

    record NutritionSummaryView(
            LocalDate date,
            int logCount,
            NutrientValues totals,
            List<String> missingFields,
            boolean hasIncompleteData,
            boolean dietPlansEnabled,
            DietReferenceTotals activeDietPlanReference) {}

    record CreateLabelScanCommand(
            UUID studentId, UUID assetId, UUID idempotencyKey, String traceId) {}

    record ConfirmLabelScanCommand(
            UUID studentId,
            UUID scanId,
            String foodName,
            String brand,
            ServingUnit baseUnit,
            BigDecimal baseAmount,
            BigDecimal densityGPerMl,
            NutrientValues confirmedNutrients,
            UUID idempotencyKey,
            String traceId) {}

    record ConfirmLabelScanResult(LabelScan scan, NutritionFood confirmedFood) {}

    record DietPlansView(
            boolean dietPlansEnabled, boolean healthDataSharingGranted, List<DietPlan> plans) {}

    record DietItemInput(
            int ordinal,
            MealSlot mealSlot,
            String foodName,
            BigDecimal amount,
            ServingUnit unit,
            BigDecimal energyKcal,
            BigDecimal proteinG,
            BigDecimal carbsG,
            BigDecimal fatG,
            String notes) {}

    record CreateDietPlanCommand(
            Actor actor,
            UUID studentId,
            String professionalRegistry,
            String title,
            String notes,
            LocalDate validFrom,
            LocalDate validTo,
            List<DietItemInput> items,
            String traceId) {}

    record PublishDietPlanCommand(
            Actor actor, UUID dietPlanId, UUID idempotencyKey, String traceId) {}
}
