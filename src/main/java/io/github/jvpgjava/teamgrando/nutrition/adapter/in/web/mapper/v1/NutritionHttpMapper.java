package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.ConfirmLabelScanResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.DietItemRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.DietItemResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.DietPlanResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.DietPlansResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.FoodPageResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.FoodResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.FoodSnapshotRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.FoodSnapshotResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.LabelScanResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.MealLogPageResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.MealLogResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.NutrientValuesDto;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.NutritionSummaryResponse;
import io.github.jvpgjava.teamgrando.nutrition.application.port.in.NutritionUseCase;
import io.github.jvpgjava.teamgrando.nutrition.domain.exception.NutritionException;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietItem;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.DietPlan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSnapshot;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.FoodSource;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.LabelScan;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealLog;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutrientValues;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.NutritionFood;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class NutritionHttpMapper {

    public String toEtag(long version) {
        return "\"" + version + "\"";
    }

    public long parseIfMatch(String ifMatchHeader) {
        if (ifMatchHeader == null || ifMatchHeader.isBlank()) {
            throw new NutritionException(
                    ErrorCode.PRECONDITION_REQUIRED,
                    "Cabeçalho If-Match é obrigatório para esta operação.");
        }
        String cleaned = ifMatchHeader.trim();
        if (cleaned.startsWith("W/")) {
            cleaned = cleaned.substring(2).trim();
        }
        if (cleaned.startsWith("\"") && cleaned.endsWith("\"") && cleaned.length() >= 2) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        try {
            return Long.parseLong(cleaned);
        } catch (NumberFormatException ex) {
            throw new NutritionException(
                    ErrorCode.PRECONDITION_REQUIRED, "Cabeçalho If-Match possui formato inválido.");
        }
    }

    public String resolveTraceId(HttpServletRequest request) {
        Object attr = request != null ? request.getAttribute("traceId") : null;
        if (attr instanceof String s && !s.isBlank()) {
            return s;
        }
        String header = request != null ? request.getHeader("X-Request-Id") : null;
        return header != null && !header.isBlank() ? header : "none";
    }

    public NutrientValues toDomainNutrients(NutrientValuesDto dto) {
        if (dto == null) {
            return NutrientValues.ALL_UNKNOWN;
        }
        return new NutrientValues(
                dto.energyKcal(),
                dto.proteinG(),
                dto.carbsG(),
                dto.fatG(),
                dto.fiberG(),
                dto.sodiumMg());
    }

    public NutrientValuesDto toNutrientDto(NutrientValues v) {
        if (v == null) {
            return new NutrientValuesDto(null, null, null, null, null, null);
        }
        return new NutrientValuesDto(
                v.energyKcal(), v.proteinG(), v.carbsG(), v.fatG(), v.fiberG(), v.sodiumMg());
    }

    public FoodSnapshot toManualSnapshot(FoodSnapshotRequest req) {
        if (req == null) {
            return null;
        }
        return new FoodSnapshot(
                req.name(),
                req.brand(),
                FoodSource.MANUAL,
                req.baseUnit(),
                req.baseAmount(),
                req.densityGPerMl(),
                toDomainNutrients(req.baseNutrients()));
    }

    public FoodSnapshotResponse toFoodSnapshotResponse(FoodSnapshot s) {
        return new FoodSnapshotResponse(
                s.name(),
                s.brand(),
                s.source().name(),
                s.baseUnit().name(),
                s.baseAmount(),
                s.densityGPerMl(),
                toNutrientDto(s.baseNutrients()));
    }

    public FoodResponse toFoodResponse(NutritionFood f) {
        return new FoodResponse(
                f.id(),
                f.code(),
                f.name(),
                f.brand(),
                f.source().name(),
                f.baseUnit().name(),
                f.baseAmount(),
                f.densityGPerMl(),
                toNutrientDto(f.baseNutrients()),
                f.createdAt(),
                f.updatedAt());
    }

    public FoodPageResponse toFoodPageResponse(NutritionUseCase.FoodPageResult page) {
        return new FoodPageResponse(
                page.items().stream().map(this::toFoodResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public MealLogResponse toMealLogResponse(MealLog log) {
        return new MealLogResponse(
                log.id(),
                log.studentId(),
                log.localDate(),
                log.timezone(),
                log.mealSlot().name(),
                log.foodId(),
                toFoodSnapshotResponse(log.foodSnapshot()),
                log.consumedAmount(),
                log.consumedUnit().name(),
                toNutrientDto(log.calculatedNutrients()),
                log.calculatedNutrients().missingFieldNames(),
                log.note(),
                log.voluntaryReflection(),
                log.createdAt(),
                log.updatedAt(),
                log.version());
    }

    public MealLogPageResponse toMealLogPageResponse(NutritionUseCase.MealLogPageResult page) {
        return new MealLogPageResponse(
                page.items().stream().map(this::toMealLogResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public NutritionSummaryResponse toSummaryResponse(NutritionUseCase.NutritionSummaryView view) {
        NutritionSummaryResponse.DietReferenceTotalsDto refDto = null;
        if (view.activeDietPlanReference() != null) {
            NutritionUseCase.DietReferenceTotals r = view.activeDietPlanReference();
            refDto =
                    new NutritionSummaryResponse.DietReferenceTotalsDto(
                            r.dietPlanId(),
                            r.versionNumber(),
                            r.title(),
                            r.energyKcal(),
                            r.proteinG(),
                            r.carbsG(),
                            r.fatG(),
                            r.missingFields());
        }
        return new NutritionSummaryResponse(
                view.date(),
                view.logCount(),
                toNutrientDto(view.totals()),
                view.missingFields(),
                view.hasIncompleteData(),
                view.dietPlansEnabled(),
                refDto);
    }

    public LabelScanResponse toLabelScanResponse(LabelScan s) {
        return new LabelScanResponse(
                s.id(),
                s.studentId(),
                s.assetId(),
                s.status().name(),
                s.providerName(),
                s.parsedFoodName(),
                s.parsedBrand(),
                s.parsedBaseUnit() != null ? s.parsedBaseUnit().name() : null,
                s.parsedBaseAmount(),
                s.parsedDensityGPerMl(),
                toNutrientDto(s.parsedNutrients()),
                s.confidence(),
                s.confirmedFoodId(),
                s.createdAt(),
                s.confirmedAt());
    }

    public ConfirmLabelScanResponse toConfirmLabelScanResponse(
            NutritionUseCase.ConfirmLabelScanResult res) {
        return new ConfirmLabelScanResponse(
                toLabelScanResponse(res.scan()), toFoodResponse(res.confirmedFood()));
    }

    public List<NutritionUseCase.DietItemInput> toDietItemInputs(List<DietItemRequest> requests) {
        return requests.stream()
                .map(r ->
                        new NutritionUseCase.DietItemInput(
                                r.ordinal(),
                                r.mealSlot(),
                                r.foodName(),
                                r.amount(),
                                r.unit(),
                                r.energyKcal(),
                                r.proteinG(),
                                r.carbsG(),
                                r.fatG(),
                                r.notes()))
                .toList();
    }

    public DietItemResponse toDietItemResponse(DietItem item) {
        return new DietItemResponse(
                item.id(),
                item.ordinal(),
                item.mealSlot().name(),
                item.foodName(),
                item.amount(),
                item.unit().name(),
                item.energyKcal(),
                item.proteinG(),
                item.carbsG(),
                item.fatG(),
                item.notes());
    }

    public DietPlanResponse toDietPlanResponse(DietPlan p) {
        return new DietPlanResponse(
                p.id(),
                p.studentId(),
                p.nutritionistId(),
                p.professionalRegistry(),
                p.title(),
                p.notes(),
                p.source().name(),
                p.versionNumber(),
                p.status().name(),
                p.validFrom(),
                p.validTo(),
                p.publishedAt(),
                p.createdAt(),
                p.items().stream().map(this::toDietItemResponse).toList());
    }

    public DietPlansResponse toDietPlansResponse(NutritionUseCase.DietPlansView v) {
        return new DietPlansResponse(
                v.dietPlansEnabled(),
                v.healthDataSharingGranted(),
                v.plans().stream().map(this::toDietPlanResponse).toList());
    }
}
