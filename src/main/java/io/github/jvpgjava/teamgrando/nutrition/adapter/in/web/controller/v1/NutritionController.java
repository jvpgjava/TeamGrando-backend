package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.apidocs.v1.NutritionApiDocs;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.ConfirmLabelScanRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.ConfirmLabelScanResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.CreateLabelScanRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.CreateMealLogRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.DietPlansResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.FoodPageResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.LabelScanResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.MealLogPageResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.MealLogResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.NutritionSummaryResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.UpdateMealLogRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.mapper.v1.NutritionHttpMapper;
import io.github.jvpgjava.teamgrando.nutrition.application.port.in.NutritionUseCase;
import io.github.jvpgjava.teamgrando.nutrition.domain.model.MealLog;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public final class NutritionController implements NutritionApiDocs {

    private final NutritionUseCase nutritionUseCase;
    private final NutritionHttpMapper mapper;

    public NutritionController(NutritionUseCase nutritionUseCase, NutritionHttpMapper mapper) {
        this.nutritionUseCase = nutritionUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/foods")
    public ResponseEntity<FoodPageResponse> searchFoods(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toFoodPageResponse(
                        nutritionUseCase.searchFoods(
                                new NutritionUseCase.SearchFoodsQuery(
                                        principal.accountId(),
                                        q,
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @GetMapping("/me/meal-logs")
    public ResponseEntity<MealLogPageResponse> listMyMealLogs(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toMealLogPageResponse(
                        nutritionUseCase.listMyMealLogs(
                                new NutritionUseCase.ListMealLogsQuery(
                                        principal.accountId(),
                                        from,
                                        to,
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @PostMapping("/me/meal-logs")
    public ResponseEntity<MealLogResponse> createMealLog(
            @Valid @RequestBody CreateMealLogRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        MealLog created =
                nutritionUseCase.createMealLog(
                        new NutritionUseCase.CreateMealLogCommand(
                                principal.accountId(),
                                request.date(),
                                request.timezone(),
                                request.mealSlot(),
                                request.foodId(),
                                mapper.toManualSnapshot(request.foodSnapshot()),
                                request.amount(),
                                request.unit(),
                                request.note(),
                                Boolean.TRUE.equals(request.voluntaryReflection()),
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.ETAG, mapper.toEtag(created.version()))
                .body(mapper.toMealLogResponse(created));
    }

    @Override
    @PatchMapping("/me/meal-logs/{id}")
    public ResponseEntity<MealLogResponse> updateMealLog(
            @PathVariable("id") UUID mealLogId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody UpdateMealLogRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        MealLog updated =
                nutritionUseCase.updateMealLog(
                        new NutritionUseCase.UpdateMealLogCommand(
                                principal.accountId(),
                                mealLogId,
                                request.date(),
                                request.mealSlot(),
                                request.amount(),
                                request.unit(),
                                request.note(),
                                Boolean.TRUE.equals(request.clearNote()),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, mapper.toEtag(updated.version()))
                .body(mapper.toMealLogResponse(updated));
    }

    @Override
    @DeleteMapping("/me/meal-logs/{id}")
    public ResponseEntity<Void> deleteMealLog(
            @PathVariable("id") UUID mealLogId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        nutritionUseCase.deleteMealLog(
                new NutritionUseCase.DeleteMealLogCommand(
                        principal.accountId(),
                        mealLogId,
                        expectedVersion,
                        mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.noContent().build();
    }

    @Override
    @GetMapping("/me/nutrition-summary")
    public ResponseEntity<NutritionSummaryResponse> getMyNutritionSummary(
            @RequestParam(required = false) LocalDate date,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toSummaryResponse(
                        nutritionUseCase.getMyNutritionSummary(principal.accountId(), date)));
    }

    @Override
    @PostMapping("/me/label-scans")
    public ResponseEntity<LabelScanResponse> createLabelScan(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody(required = false) CreateLabelScanRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        UUID assetId = request != null ? request.assetId() : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toLabelScanResponse(
                                nutritionUseCase.createLabelScan(
                                        new NutritionUseCase.CreateLabelScanCommand(
                                                principal.accountId(),
                                                assetId,
                                                idempotencyKey,
                                                mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @GetMapping("/me/label-scans/{id}")
    public ResponseEntity<LabelScanResponse> getMyLabelScan(
            @PathVariable("id") UUID scanId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toLabelScanResponse(
                        nutritionUseCase.getMyLabelScan(principal.accountId(), scanId)));
    }

    @Override
    @PostMapping("/me/label-scans/{id}/confirm")
    public ResponseEntity<ConfirmLabelScanResponse> confirmLabelScan(
            @PathVariable("id") UUID scanId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody ConfirmLabelScanRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                mapper.toConfirmLabelScanResponse(
                        nutritionUseCase.confirmLabelScan(
                                new NutritionUseCase.ConfirmLabelScanCommand(
                                        principal.accountId(),
                                        scanId,
                                        request.foodName(),
                                        request.brand(),
                                        request.baseUnit(),
                                        request.baseAmount(),
                                        request.densityGPerMl(),
                                        mapper.toDomainNutrients(request.confirmedFields()),
                                        idempotencyKey,
                                        mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @GetMapping("/me/diet-plans")
    public ResponseEntity<DietPlansResponse> listMyDietPlans(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toDietPlansResponse(
                        nutritionUseCase.listMyDietPlans(principal.accountId())));
    }
}
