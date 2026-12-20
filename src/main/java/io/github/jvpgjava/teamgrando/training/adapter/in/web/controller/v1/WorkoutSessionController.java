package io.github.jvpgjava.teamgrando.training.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.apidocs.v1.WorkoutSessionApiDocs;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CancelWorkoutSessionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CompleteWorkoutSessionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CorrectWorkoutSessionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.RecordWorkoutSetRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.StartWorkoutSessionRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.UpdateWorkoutSetRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutCorrectionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSessionPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSessionResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.WorkoutSetResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.mapper.v1.TrainingHttpMapper;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.mapper.v1.WorkoutHttpMapper;
import io.github.jvpgjava.teamgrando.training.application.port.in.WorkoutSessionUseCase;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSessionStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSetRecord;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Instant;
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
public final class WorkoutSessionController implements WorkoutSessionApiDocs {

    private final WorkoutSessionUseCase workoutSessionUseCase;
    private final TrainingHttpMapper trainingMapper;
    private final WorkoutHttpMapper workoutMapper;

    public WorkoutSessionController(
            WorkoutSessionUseCase workoutSessionUseCase,
            TrainingHttpMapper trainingMapper,
            WorkoutHttpMapper workoutMapper) {
        this.workoutSessionUseCase = workoutSessionUseCase;
        this.trainingMapper = trainingMapper;
        this.workoutMapper = workoutMapper;
    }

    @Override
    @PostMapping("/me/workout-sessions")
    public ResponseEntity<WorkoutSessionResponse> startSession(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody StartWorkoutSessionRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        WorkoutSessionUseCase.SessionDetailView view =
                workoutSessionUseCase.startSession(
                        new WorkoutSessionUseCase.StartSessionCommand(
                                principal.accountId(),
                                request.assignmentId(),
                                request.dayId(),
                                request.clientId(),
                                request.startedAt(),
                                request.notes(),
                                idempotencyKey,
                                trainingMapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .eTag(trainingMapper.toEtag(view.session().version()))
                .body(workoutMapper.toSessionResponse(view));
    }

    @Override
    @GetMapping("/me/workout-sessions")
    public ResponseEntity<WorkoutSessionPageResponse> listMySessions(
            @RequestParam(required = false) WorkoutSessionStatus status,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        WorkoutSessionUseCase.SessionPageResult page =
                workoutSessionUseCase.listMySessions(
                        new WorkoutSessionUseCase.ListMySessionsQuery(
                                principal.accountId(),
                                status,
                                from,
                                to,
                                cursor,
                                limit != null ? limit : 20));
        return ResponseEntity.ok(workoutMapper.toSessionPageResponse(page));
    }

    @Override
    @GetMapping("/me/workout-sessions/{id}")
    public ResponseEntity<WorkoutSessionResponse> getMySession(
            @PathVariable("id") UUID sessionId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        WorkoutSessionUseCase.SessionDetailView view =
                workoutSessionUseCase.getMySession(principal.accountId(), sessionId);
        return ResponseEntity.ok()
                .eTag(trainingMapper.toEtag(view.session().version()))
                .body(workoutMapper.toSessionResponse(view));
    }

    @Override
    @PostMapping("/me/workout-sessions/{id}/sets")
    public ResponseEntity<WorkoutSetResponse> recordSet(
            @PathVariable("id") UUID sessionId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody RecordWorkoutSetRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        WorkoutSetRecord saved =
                workoutSessionUseCase.recordSet(
                        new WorkoutSessionUseCase.RecordSetCommand(
                                principal.accountId(),
                                sessionId,
                                request.prescribedExerciseId(),
                                request.ordinal(),
                                request.reps(),
                                request.loadKg(),
                                request.loadMode(),
                                request.durationSeconds(),
                                request.rpe(),
                                Boolean.TRUE.equals(request.warmup()),
                                Boolean.TRUE.equals(request.skipped()),
                                request.skipReason(),
                                request.note(),
                                request.clientId(),
                                idempotencyKey,
                                trainingMapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .eTag(trainingMapper.toEtag(saved.version()))
                .body(workoutMapper.toSetResponse(saved));
    }

    @Override
    @PatchMapping("/me/workout-sessions/{id}/sets/{setId}")
    public ResponseEntity<WorkoutSetResponse> updateSet(
            @PathVariable("id") UUID sessionId,
            @PathVariable("setId") UUID setId,
            @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @Valid @RequestBody UpdateWorkoutSetRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = trainingMapper.parseIfMatch(ifMatch);
        WorkoutSetRecord updated =
                workoutSessionUseCase.updateSet(
                        new WorkoutSessionUseCase.UpdateSetCommand(
                                principal.accountId(),
                                sessionId,
                                setId,
                                request.reps(),
                                Boolean.TRUE.equals(request.clearReps()),
                                request.loadKg(),
                                Boolean.TRUE.equals(request.clearLoadKg()),
                                request.loadMode(),
                                request.durationSeconds(),
                                Boolean.TRUE.equals(request.clearDurationSeconds()),
                                request.rpe(),
                                Boolean.TRUE.equals(request.clearRpe()),
                                request.warmup(),
                                request.skipped(),
                                request.skipReason(),
                                request.note(),
                                expectedVersion,
                                trainingMapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .eTag(trainingMapper.toEtag(updated.version()))
                .body(workoutMapper.toSetResponse(updated));
    }

    @Override
    @DeleteMapping("/me/workout-sessions/{id}/sets/{setId}")
    public ResponseEntity<Void> deleteSet(
            @PathVariable("id") UUID sessionId,
            @PathVariable("setId") UUID setId,
            @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = trainingMapper.parseIfMatch(ifMatch);
        workoutSessionUseCase.deleteSet(
                new WorkoutSessionUseCase.DeleteSetCommand(
                        principal.accountId(),
                        sessionId,
                        setId,
                        expectedVersion,
                        trainingMapper.resolveTraceId(httpRequest)));
        return ResponseEntity.noContent().build();
    }

    @Override
    @PostMapping("/me/workout-sessions/{id}/complete")
    public ResponseEntity<WorkoutSessionResponse> completeSession(
            @PathVariable("id") UUID sessionId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody(required = false) CompleteWorkoutSessionRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        WorkoutSessionUseCase.SessionDetailView view =
                workoutSessionUseCase.completeSession(
                        new WorkoutSessionUseCase.CompleteSessionCommand(
                                principal.accountId(),
                                sessionId,
                                request != null ? request.finishedAt() : null,
                                request != null ? request.notes() : null,
                                idempotencyKey,
                                trainingMapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .eTag(trainingMapper.toEtag(view.session().version()))
                .body(workoutMapper.toSessionResponse(view));
    }

    @Override
    @PostMapping("/me/workout-sessions/{id}/cancel")
    public ResponseEntity<WorkoutSessionResponse> cancelSession(
            @PathVariable("id") UUID sessionId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody(required = false) CancelWorkoutSessionRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        WorkoutSessionUseCase.SessionDetailView view =
                workoutSessionUseCase.cancelSession(
                        new WorkoutSessionUseCase.CancelSessionCommand(
                                principal.accountId(),
                                sessionId,
                                request != null ? request.reason() : null,
                                idempotencyKey,
                                trainingMapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .eTag(trainingMapper.toEtag(view.session().version()))
                .body(workoutMapper.toSessionResponse(view));
    }

    @Override
    @PostMapping("/me/workout-sessions/{id}/corrections")
    public ResponseEntity<WorkoutCorrectionResponse> correctSession(
            @PathVariable("id") UUID sessionId,
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody CorrectWorkoutSessionRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        WorkoutSessionUseCase.CorrectionResult result =
                workoutSessionUseCase.correctSession(
                        new WorkoutSessionUseCase.CorrectSessionCommand(
                                principal.accountId(),
                                sessionId,
                                request.reason(),
                                workoutMapper.toCorrectionItems(request.corrections()),
                                request.version(),
                                idempotencyKey,
                                trainingMapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .eTag(trainingMapper.toEtag(result.session().version()))
                .body(workoutMapper.toCorrectionResponse(result.correction()));
    }

    @Override
    @GetMapping("/coach/students/{id}/workout-sessions")
    public ResponseEntity<WorkoutSessionPageResponse> listStudentSessionsForCoach(
            @PathVariable("id") UUID studentId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) UUID exerciseId,
            @RequestParam(required = false, defaultValue = "false") Boolean includeCanceled,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        WorkoutSessionUseCase.SessionPageResult page =
                workoutSessionUseCase.listStudentSessionsForCoach(
                        new WorkoutSessionUseCase.ListStudentSessionsForCoachQuery(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                studentId,
                                from,
                                to,
                                exerciseId,
                                Boolean.TRUE.equals(includeCanceled),
                                cursor,
                                limit != null ? limit : 20));
        return ResponseEntity.ok(workoutMapper.toSessionPageResponse(page));
    }
}
