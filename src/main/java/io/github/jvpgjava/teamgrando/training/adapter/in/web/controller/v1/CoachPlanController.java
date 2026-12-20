package io.github.jvpgjava.teamgrando.training.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.apidocs.v1.CoachPlanApiDocs;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CreatePlanRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanSummaryResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.PlanVersionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.UpdatePlanDraftRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.mapper.v1.TrainingHttpMapper;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingPlanUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/api/v1/coach/plans")
public final class CoachPlanController implements CoachPlanApiDocs {

    private final TrainingPlanUseCase trainingPlanUseCase;
    private final TrainingHttpMapper mapper;

    public CoachPlanController(TrainingPlanUseCase trainingPlanUseCase, TrainingHttpMapper mapper) {
        this.trainingPlanUseCase = trainingPlanUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping
    public ResponseEntity<PlanPageResponse> listPlans(
            @RequestParam(required = false) UUID coachId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        TrainingPlanUseCase.PlanPageResult page =
                trainingPlanUseCase.listPlans(
                        new TrainingPlanUseCase.ListPlansQuery(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                coachId,
                                cursor,
                                limit != null ? limit : 20));
        return ResponseEntity.ok(mapper.toPlanPageResponse(page));
    }

    @Override
    @PostMapping
    public ResponseEntity<PlanSummaryResponse> createPlan(
            @Valid @RequestBody CreatePlanRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        TrainingPlanUseCase.PlanSummaryResult created =
                trainingPlanUseCase.createPlan(
                        new TrainingPlanUseCase.CreatePlanCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                request.title(),
                                request.description(),
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mapper.toPlanSummaryResponse(created));
    }

    @Override
    @GetMapping("/{id}/draft")
    public ResponseEntity<PlanVersionResponse> getDraft(
            @PathVariable("id") UUID planId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        TrainingPlanUseCase.PlanVersionView view =
                trainingPlanUseCase.getDraft(
                        new TrainingPlanUseCase.GetDraftQuery(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                planId));
        return ResponseEntity.ok()
                .eTag(mapper.toEtag(view.planVersion().version()))
                .body(mapper.toPlanVersionResponse(view.planVersion(), view.exercisesById()));
    }

    @Override
    @PatchMapping("/{id}/draft")
    public ResponseEntity<PlanVersionResponse> updateDraft(
            @PathVariable("id") UUID planId,
            @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @Valid @RequestBody UpdatePlanDraftRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        TrainingPlanUseCase.PlanVersionView view =
                trainingPlanUseCase.updateDraft(
                        new TrainingPlanUseCase.UpdateDraftCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                planId,
                                request.title(),
                                request.description(),
                                mapper.toDayInputs(request.days()),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .eTag(mapper.toEtag(view.planVersion().version()))
                .body(mapper.toPlanVersionResponse(view.planVersion(), view.exercisesById()));
    }

    @Override
    @PostMapping("/{id}/publish")
    public ResponseEntity<PlanVersionResponse> publishPlan(
            @PathVariable("id") UUID planId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        TrainingPlanUseCase.PlanVersionView view =
                trainingPlanUseCase.publishPlan(
                        new TrainingPlanUseCase.PublishPlanCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                planId,
                                idempotencyKey,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(mapper.toPlanVersionResponse(view.planVersion(), view.exercisesById()));
    }
}
