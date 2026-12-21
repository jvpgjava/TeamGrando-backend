package io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.apidocs.v1.NutritionistDietApiDocs;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.CreateDietPlanRequest;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.dto.v1.DietPlanResponse;
import io.github.jvpgjava.teamgrando.nutrition.adapter.in.web.mapper.v1.NutritionHttpMapper;
import io.github.jvpgjava.teamgrando.nutrition.application.port.in.NutritionUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/nutritionist/diet-plans")
public final class NutritionistDietController implements NutritionistDietApiDocs {

    private final NutritionUseCase nutritionUseCase;
    private final NutritionHttpMapper mapper;

    public NutritionistDietController(
            NutritionUseCase nutritionUseCase, NutritionHttpMapper mapper) {
        this.nutritionUseCase = nutritionUseCase;
        this.mapper = mapper;
    }

    @Override
    @PostMapping
    public ResponseEntity<DietPlanResponse> createDietPlanDraft(
            @Valid @RequestBody CreateDietPlanRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toDietPlanResponse(
                                nutritionUseCase.createDietPlanDraft(
                                        new NutritionUseCase.CreateDietPlanCommand(
                                                toActor(principal),
                                                request.studentId(),
                                                request.professionalRegistry(),
                                                request.title(),
                                                request.notes(),
                                                request.validFrom(),
                                                request.validTo(),
                                                mapper.toDietItemInputs(request.items()),
                                                mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @PostMapping("/{id}/publish")
    public ResponseEntity<DietPlanResponse> publishDietPlan(
            @PathVariable("id") UUID dietPlanId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                mapper.toDietPlanResponse(
                        nutritionUseCase.publishDietPlan(
                                new NutritionUseCase.PublishDietPlanCommand(
                                        toActor(principal),
                                        dietPlanId,
                                        idempotencyKey,
                                        mapper.resolveTraceId(httpRequest)))));
    }

    private static NutritionUseCase.Actor toActor(AuthenticatedPrincipal principal) {
        return new NutritionUseCase.Actor(
                principal.accountId(), principal.roles(), principal.mfaEnrollmentRequired());
    }
}
