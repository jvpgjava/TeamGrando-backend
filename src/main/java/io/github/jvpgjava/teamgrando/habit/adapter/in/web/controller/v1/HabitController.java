package io.github.jvpgjava.teamgrando.habit.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.apidocs.v1.HabitApiDocs;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.CreateHabitGoalRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitAppealResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitCheckinPageResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitCheckinResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitGoalResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.HabitTemplateResponse;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.OpenAppealRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.SubmitCheckinRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1.UpdateHabitGoalRequest;
import io.github.jvpgjava.teamgrando.habit.adapter.in.web.mapper.v1.HabitHttpMapper;
import io.github.jvpgjava.teamgrando.habit.application.port.in.HabitUseCase;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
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
@RequestMapping("/api/v1")
public final class HabitController implements HabitApiDocs {

    private final HabitUseCase habitUseCase;
    private final HabitHttpMapper mapper;

    public HabitController(HabitUseCase habitUseCase, HabitHttpMapper mapper) {
        this.habitUseCase = habitUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/habit-templates")
    public ResponseEntity<List<HabitTemplateResponse>> listTemplates(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                habitUseCase.listTemplates().stream().map(mapper::toTemplateResponse).toList());
    }

    @Override
    @GetMapping("/me/habits")
    public ResponseEntity<List<HabitGoalResponse>> listMyHabits(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                habitUseCase.listMyHabits(principal.accountId()).stream()
                        .map(mapper::toGoalResponse)
                        .toList());
    }

    @Override
    @PostMapping("/me/habits")
    public ResponseEntity<HabitGoalResponse> createMyHabit(
            @Valid @RequestBody CreateHabitGoalRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        HabitGoal created =
                habitUseCase.createMyHabit(
                        new HabitUseCase.CreateHabitCommand(
                                principal.accountId(),
                                request.templateId(),
                                request.title(),
                                request.timezone(),
                                request.startDate(),
                                request.endDate(),
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.ETAG, mapper.toEtag(created.version()))
                .body(mapper.toGoalResponse(created));
    }

    @Override
    @PatchMapping("/me/habits/{id}")
    public ResponseEntity<HabitGoalResponse> updateMyHabit(
            @PathVariable("id") UUID habitId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody UpdateHabitGoalRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        HabitGoal updated =
                habitUseCase.updateMyHabit(
                        new HabitUseCase.UpdateHabitCommand(
                                principal.accountId(),
                                habitId,
                                request.title(),
                                request.timezone(),
                                request.status(),
                                request.endDate(),
                                Boolean.TRUE.equals(request.clearEndDate()),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, mapper.toEtag(updated.version()))
                .body(mapper.toGoalResponse(updated));
    }

    @Override
    @PostMapping("/me/habits/{id}/checkins")
    public ResponseEntity<HabitCheckinResponse> submitCheckin(
            @PathVariable("id") UUID habitId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody(required = false) SubmitCheckinRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        SubmitCheckinRequest body =
                request != null ? request : new SubmitCheckinRequest(null, null, null, null);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toCheckinResponse(
                                habitUseCase.submitCheckin(
                                        new HabitUseCase.SubmitCheckinCommand(
                                                principal.accountId(),
                                                habitId,
                                                body.localDate(),
                                                body.assetId(),
                                                Boolean.TRUE.equals(
                                                        body.usedAccessibleAlternative()),
                                                body.note(),
                                                idempotencyKey,
                                                mapper.resolveTraceId(httpRequest)))));
    }

    @Override
    @GetMapping("/me/habit-checkins")
    public ResponseEntity<HabitCheckinPageResponse> listMyCheckins(
            @RequestParam(required = false) UUID goalId,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toCheckinPageResponse(
                        habitUseCase.listMyCheckins(
                                new HabitUseCase.ListMyCheckinsQuery(
                                        principal.accountId(),
                                        goalId,
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @PostMapping("/me/habit-checkins/{id}/appeals")
    public ResponseEntity<HabitAppealResponse> openAppeal(
            @PathVariable("id") UUID checkinId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody OpenAppealRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toAppealResponse(
                                habitUseCase.openAppeal(
                                        new HabitUseCase.OpenAppealCommand(
                                                principal.accountId(),
                                                checkinId,
                                                request.reason(),
                                                idempotencyKey,
                                                mapper.resolveTraceId(httpRequest)))));
    }
}
