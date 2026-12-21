package io.github.jvpgjava.teamgrando.health.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.apidocs.v1.HealthApiDocs;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.CreateHealthGoalRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.CreateMeasurementRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.GoalReflectionResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.HealthGoalResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.MeasurementPageResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.MeasurementResponse;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.RecordGoalReflectionRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.UpdateHealthGoalRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1.UpdateMeasurementRequest;
import io.github.jvpgjava.teamgrando.health.adapter.in.web.mapper.v1.HealthHttpMapper;
import io.github.jvpgjava.teamgrando.health.application.port.in.HealthUseCase;
import io.github.jvpgjava.teamgrando.health.domain.model.BodyMeasurement;
import io.github.jvpgjava.teamgrando.health.domain.model.PrivateHealthGoal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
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
@RequestMapping("/api/v1/me")
public final class HealthController implements HealthApiDocs {

    private final HealthUseCase healthUseCase;
    private final HealthHttpMapper mapper;

    public HealthController(HealthUseCase healthUseCase, HealthHttpMapper mapper) {
        this.healthUseCase = healthUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/measurements")
    public ResponseEntity<MeasurementPageResponse> listMyMeasurements(
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toMeasurementPageResponse(
                        healthUseCase.listMyMeasurements(
                                new HealthUseCase.ListMeasurementsQuery(
                                        principal.accountId(),
                                        from,
                                        to,
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @PostMapping("/measurements")
    public ResponseEntity<MeasurementResponse> createMeasurement(
            @Valid @RequestBody(required = false) CreateMeasurementRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        CreateMeasurementRequest body =
                request != null
                        ? request
                        : new CreateMeasurementRequest(
                                null, null, null, null, null, null, null, null, null, null, null);
        BodyMeasurement created =
                healthUseCase.createMeasurement(
                        new HealthUseCase.CreateMeasurementCommand(
                                principal.accountId(),
                                body.takenAt(),
                                body.timezone(),
                                body.weightKg(),
                                body.heightCm(),
                                body.bodyFatPct(),
                                body.leanMassKg(),
                                body.waistCm(),
                                body.method(),
                                body.source(),
                                body.sharedFields(),
                                body.note(),
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.ETAG, mapper.toEtag(created.version()))
                .body(mapper.toMeasurementResponse(created));
    }

    @Override
    @PatchMapping("/measurements/{id}")
    public ResponseEntity<MeasurementResponse> updateMeasurement(
            @PathVariable("id") UUID measurementId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody UpdateMeasurementRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        BodyMeasurement updated =
                healthUseCase.updateMeasurement(
                        new HealthUseCase.UpdateMeasurementCommand(
                                principal.accountId(),
                                measurementId,
                                request.takenAt(),
                                request.weightKg(),
                                Boolean.TRUE.equals(request.clearWeightKg()),
                                request.heightCm(),
                                Boolean.TRUE.equals(request.clearHeightCm()),
                                request.bodyFatPct(),
                                Boolean.TRUE.equals(request.clearBodyFatPct()),
                                request.leanMassKg(),
                                Boolean.TRUE.equals(request.clearLeanMassKg()),
                                request.waistCm(),
                                Boolean.TRUE.equals(request.clearWaistCm()),
                                request.method(),
                                request.source(),
                                request.sharedFields(),
                                request.note(),
                                Boolean.TRUE.equals(request.clearNote()),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, mapper.toEtag(updated.version()))
                .body(mapper.toMeasurementResponse(updated));
    }

    @Override
    @DeleteMapping("/measurements/{id}")
    public ResponseEntity<Void> deleteMeasurement(
            @PathVariable("id") UUID measurementId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        healthUseCase.deleteMeasurement(
                new HealthUseCase.DeleteMeasurementCommand(
                        principal.accountId(),
                        measurementId,
                        expectedVersion,
                        mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.noContent().build();
    }

    @Override
    @GetMapping("/goals")
    public ResponseEntity<List<HealthGoalResponse>> listMyGoals(
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                healthUseCase.listMyGoals(principal.accountId()).stream()
                        .map(mapper::toGoalProgressResponse)
                        .toList());
    }

    @Override
    @PostMapping("/goals")
    public ResponseEntity<HealthGoalResponse> createGoal(
            @Valid @RequestBody CreateHealthGoalRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        PrivateHealthGoal created =
                healthUseCase.createGoal(
                        new HealthUseCase.CreateGoalCommand(
                                principal.accountId(),
                                request.kind(),
                                request.title(),
                                request.privateTargetValue(),
                                request.unit(),
                                request.startDate(),
                                request.targetDate(),
                                request.note(),
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .header(HttpHeaders.ETAG, mapper.toEtag(created.version()))
                .body(mapper.toGoalResponse(created));
    }

    @Override
    @PatchMapping("/goals/{id}")
    public ResponseEntity<HealthGoalResponse> updateGoal(
            @PathVariable("id") UUID goalId,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody UpdateHealthGoalRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        PrivateHealthGoal updated =
                healthUseCase.updateGoal(
                        new HealthUseCase.UpdateGoalCommand(
                                principal.accountId(),
                                goalId,
                                request.title(),
                                request.privateTargetValue(),
                                Boolean.TRUE.equals(request.clearTargetValue()),
                                request.unit(),
                                request.status(),
                                request.targetDate(),
                                Boolean.TRUE.equals(request.clearTargetDate()),
                                request.note(),
                                Boolean.TRUE.equals(request.clearNote()),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .header(HttpHeaders.ETAG, mapper.toEtag(updated.version()))
                .body(mapper.toGoalResponse(updated));
    }

    @Override
    @PostMapping("/goals/{id}/reflections")
    public ResponseEntity<GoalReflectionResponse> recordGoalReflection(
            @PathVariable("id") UUID goalId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody RecordGoalReflectionRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(
                        mapper.toReflectionResponse(
                                healthUseCase.recordGoalReflection(
                                        new HealthUseCase.RecordGoalReflectionCommand(
                                                principal.accountId(),
                                                goalId,
                                                request.reflectionDate(),
                                                request.note(),
                                                request.moodTag(),
                                                Boolean.TRUE.equals(request.requestNeutralCredit()),
                                                idempotencyKey,
                                                mapper.resolveTraceId(httpRequest)))));
    }
}
