package io.github.jvpgjava.teamgrando.training.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.apidocs.v1.TrainingAssignmentApiDocs;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.CreateAssignmentRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.TrainingAssignmentPageResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.TrainingAssignmentResponse;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1.UpdateAssignmentRequest;
import io.github.jvpgjava.teamgrando.training.adapter.in.web.mapper.v1.TrainingHttpMapper;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingAssignmentUseCase;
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
@RequestMapping("/api/v1")
public final class TrainingAssignmentController implements TrainingAssignmentApiDocs {

    private final TrainingAssignmentUseCase assignmentUseCase;
    private final TrainingHttpMapper mapper;

    public TrainingAssignmentController(
            TrainingAssignmentUseCase assignmentUseCase, TrainingHttpMapper mapper) {
        this.assignmentUseCase = assignmentUseCase;
        this.mapper = mapper;
    }

    @Override
    @PostMapping("/coach/assignments")
    public ResponseEntity<TrainingAssignmentResponse> createAssignment(
            @RequestHeader("Idempotency-Key") UUID idempotencyKey,
            @Valid @RequestBody CreateAssignmentRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        TrainingAssignmentUseCase.AssignmentDetailView created =
                assignmentUseCase.createAssignment(
                        new TrainingAssignmentUseCase.CreateAssignmentCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                request.studentId(),
                                request.planVersionId(),
                                request.validFrom(),
                                request.validTo(),
                                request.replacementPolicy(),
                                request.notes(),
                                idempotencyKey,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.status(HttpStatus.CREATED)
                .eTag(mapper.toEtag(created.assignment().version()))
                .body(mapper.toAssignmentResponse(created));
    }

    @Override
    @PatchMapping("/coach/assignments/{id}")
    public ResponseEntity<TrainingAssignmentResponse> updateAssignment(
            @PathVariable("id") UUID assignmentId,
            @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @Valid @RequestBody UpdateAssignmentRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        TrainingAssignmentUseCase.AssignmentDetailView updated =
                assignmentUseCase.updateAssignment(
                        new TrainingAssignmentUseCase.UpdateAssignmentCommand(
                                principal.accountId(),
                                principal.roles(),
                                principal.mfaEnrollmentRequired(),
                                assignmentId,
                                request.validFrom(),
                                request.validTo(),
                                Boolean.TRUE.equals(request.clearValidTo()),
                                request.status(),
                                request.notes(),
                                expectedVersion,
                                mapper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .eTag(mapper.toEtag(updated.assignment().version()))
                .body(mapper.toAssignmentResponse(updated));
    }

    @Override
    @GetMapping("/me/training-plans")
    public ResponseEntity<TrainingAssignmentPageResponse> listMyTrainingPlans(
            @RequestParam(required = false, defaultValue = "false") Boolean activeOnly,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        TrainingAssignmentUseCase.AssignmentPageResult page =
                assignmentUseCase.listMyTrainingPlans(
                        new TrainingAssignmentUseCase.ListMyTrainingPlansQuery(
                                principal.accountId(),
                                Boolean.TRUE.equals(activeOnly),
                                cursor,
                                limit != null ? limit : 20));
        return ResponseEntity.ok(mapper.toAssignmentPageResponse(page));
    }
}
