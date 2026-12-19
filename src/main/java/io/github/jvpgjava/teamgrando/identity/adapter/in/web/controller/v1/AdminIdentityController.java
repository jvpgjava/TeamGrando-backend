package io.github.jvpgjava.teamgrando.identity.adapter.in.web.controller.v1;

import io.github.jvpgjava.teamgrando.common.security.AuthenticatedPrincipal;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.apidocs.v1.AdminIdentityApiDocs;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.AdminAccountResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CoachAssignmentResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CreateCoachAssignmentRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.CreateStudentRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.InvitationResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.StudentPageResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.StudentSummaryResponse;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1.UpdateAdminAccountRequest;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.mapper.v1.IdentityHttpMapper;
import io.github.jvpgjava.teamgrando.identity.adapter.in.web.support.AuthTransportHelper;
import io.github.jvpgjava.teamgrando.identity.application.port.in.AdminIdentityUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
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
@RequestMapping("/api/v1/admin")
public final class AdminIdentityController implements AdminIdentityApiDocs {

    private final AdminIdentityUseCase adminIdentityUseCase;
    private final IdentityHttpMapper mapper;

    public AdminIdentityController(
            AdminIdentityUseCase adminIdentityUseCase, IdentityHttpMapper mapper) {
        this.adminIdentityUseCase = adminIdentityUseCase;
        this.mapper = mapper;
    }

    @Override
    @GetMapping("/students")
    public ResponseEntity<StudentPageResponse> listStudents(
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "20") Integer limit,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        return ResponseEntity.ok(
                mapper.toStudentPageResponse(
                        adminIdentityUseCase.listStudents(
                                new AdminIdentityUseCase.ListStudentsQuery(
                                        principal.accountId(),
                                        cursor,
                                        limit != null ? limit : 20))));
    }

    @Override
    @GetMapping("/students/{id}")
    public ResponseEntity<StudentSummaryResponse> getStudent(
            @PathVariable("id") UUID studentId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal) {
        AdminIdentityUseCase.StudentSummary summary =
                adminIdentityUseCase.getStudent(principal.accountId(), studentId);
        return ResponseEntity.ok()
                .eTag(mapper.toEtag(summary.version()))
                .body(mapper.toStudentSummaryResponse(summary));
    }

    @Override
    @PostMapping("/students")
    public ResponseEntity<StudentSummaryResponse> createStudent(
            @Valid @RequestBody CreateStudentRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        AdminIdentityUseCase.StudentSummary created =
                adminIdentityUseCase.createStudent(
                        new AdminIdentityUseCase.CreateStudentCommand(
                                principal.accountId(),
                                request.email(),
                                request.displayName(),
                                AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.created(URI.create("/api/v1/admin/students/" + created.id()))
                .eTag(mapper.toEtag(created.version()))
                .body(mapper.toStudentSummaryResponse(created));
    }

    @Override
    @PostMapping("/students/{id}/invite")
    public ResponseEntity<InvitationResponse> inviteStudent(
            @PathVariable("id") UUID studentId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        AdminIdentityUseCase.InvitationIssuedResult result =
                adminIdentityUseCase.issueInvitation(
                        new AdminIdentityUseCase.IssueInvitationCommand(
                                principal.accountId(),
                                studentId,
                                AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.created(
                        URI.create("/api/v1/admin/invitations/" + result.invitationId()))
                .body(mapper.toInvitationResponse(result));
    }

    @Override
    @PatchMapping("/accounts/{id}")
    public ResponseEntity<AdminAccountResponse> updateAccount(
            @PathVariable("id") UUID accountId,
            @RequestHeader(HttpHeaders.IF_MATCH) String ifMatch,
            @Valid @RequestBody UpdateAdminAccountRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        long expectedVersion = mapper.parseIfMatch(ifMatch);
        AdminIdentityUseCase.AdminAccountResult updated =
                adminIdentityUseCase.updateAccount(
                        new AdminIdentityUseCase.UpdateAccountCommand(
                                principal.accountId(),
                                accountId,
                                request.status(),
                                request.roles(),
                                expectedVersion,
                                AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.ok()
                .eTag(mapper.toEtag(updated.version()))
                .body(mapper.toAdminAccountResponse(updated));
    }

    @Override
    @PostMapping("/coach-assignments")
    public ResponseEntity<CoachAssignmentResponse> createCoachAssignment(
            @Valid @RequestBody CreateCoachAssignmentRequest request,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        AdminIdentityUseCase.CoachAssignmentResult created =
                adminIdentityUseCase.assignCoach(
                        new AdminIdentityUseCase.AssignCoachCommand(
                                principal.accountId(),
                                request.coachId(),
                                request.studentId(),
                                request.validFrom(),
                                request.validTo(),
                                AuthTransportHelper.resolveTraceId(httpRequest)));
        return ResponseEntity.created(URI.create("/api/v1/admin/coach-assignments/" + created.id()))
                .body(mapper.toCoachAssignmentResponse(created));
    }

    @Override
    @DeleteMapping("/coach-assignments/{id}")
    public ResponseEntity<Void> revokeCoachAssignment(
            @PathVariable("id") UUID assignmentId,
            @AuthenticationPrincipal AuthenticatedPrincipal principal,
            HttpServletRequest httpRequest) {
        adminIdentityUseCase.revokeCoachAssignment(
                principal.accountId(),
                assignmentId,
                AuthTransportHelper.resolveTraceId(httpRequest));
        return ResponseEntity.noContent().build();
    }
}
