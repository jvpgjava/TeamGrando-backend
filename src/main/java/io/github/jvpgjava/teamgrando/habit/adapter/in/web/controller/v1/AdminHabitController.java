package io.github.jvpgjava.teamgrando.habit.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.apidocs.v1.AdminHabitApiDocs;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.CreateHabitTemplateRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitCheckinPageResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitTemplateResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ResolveAppealRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ResolveAppealResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ReviewCheckinRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.ReviewResultResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.mapper.v1.HabitHttpMapper;
import io.github.jvpgjava.teamgrando.habit.application.port.in.HabitUseCase;
import io.github.jvpgjava.teamgrando.habit.domain.model.CheckinStatus;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
public final class AdminHabitController implements AdminHabitApiDocs {

    private final HabitUseCase habitUseCase;
    private final HabitHttpMapper mapper;

    public AdminHabitController(HabitUseCase habitUseCase, HabitHttpMapper mapper) {
        this.habitUseCase = habitUseCase;
        this.mapper = mapper;
    }

    @Override
    @PostMapping("/habit-templates")
    public ResponseEntity<HabitTemplateResponse> createTemplate(
            @Valid @RequestBody CreateHabitTemplateRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toTemplateResponse(
                                habitUseCase.createTemplate(
                                        new HabitUseCase.CreateTemplateCommand(
                                                toActor(principal),
                                                request.code(),
                                                request.title(),
                                                request.description(),
                                                request.frequency(),
                                                request.proofPolicy(),
                                                request.accessibleAlternative(),
                                                Boolean.TRUE.equals(request.autoApprove()),
                                                mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @GetMapping("/habit-reviews")
    public ResponseEntity<HabitCheckinPageResponse> listReviewQueue(
            @RequestParam(required = false) CheckinStatus status,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toCheckinPageResponse(
                        habitUseCase.listReviewQueue(
                                new HabitUseCase.ListReviewQueueQuery(
                                        toActor(principal),
                                        status,
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @PostMapping("/habit-checkins/{id}/review")
    public ResponseEntity<ReviewResultResponse> reviewCheckin(
            @PathVariable("id") UUID checkinId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody ReviewCheckinRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                mapper.toReviewResultResponse(
                        habitUseCase.reviewCheckin(
                                new HabitUseCase.ReviewCheckinCommand(
                                        toActor(principal),
                                        checkinId,
                                        request.decision(),
                                        request.reason(),
                                        idempotencyKey,
                                        mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @PostMapping("/appeals/{id}/resolve")
    public ResponseEntity<ResolveAppealResponse> resolveAppeal(
            @PathVariable("id") UUID appealId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody ResolveAppealRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.ok(
                mapper.toResolveAppealResponse(
                        habitUseCase.resolveAppeal(
                                new HabitUseCase.ResolveAppealCommand(
                                        toActor(principal),
                                        appealId,
                                        request.decision(),
                                        request.resolutionReason(),
                                        idempotencyKey,
                                        mapper.resolveTraceId(httpRequest)))));
    }

    private static HabitUseCase.Actor toActor(AuthenticatedPrincipal principal) {
        return new HabitUseCase.Actor(
                principal.accountId(), principal.roles(), principal.mfaEnrollmentRequired());
    }
}
