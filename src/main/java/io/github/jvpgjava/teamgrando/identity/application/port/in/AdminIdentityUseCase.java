package io.github.jvpgjava.teamgrando.identity.application.port.in;

import io.github.jvpgjava.teamgrando.identity.domain.model.AccountStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.Role;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface AdminIdentityUseCase {

    StudentPageResult listStudents(ListStudentsQuery query);

    StudentSummary getStudent(UUID actorId, UUID studentId);

    StudentSummary createStudent(CreateStudentCommand command);

    InvitationIssuedResult issueInvitation(IssueInvitationCommand command);

    AdminAccountResult updateAccount(UpdateAccountCommand command);

    CoachAssignmentResult assignCoach(AssignCoachCommand command);

    void revokeCoachAssignment(UUID actorId, UUID assignmentId, String traceId);

    record ListStudentsQuery(UUID actorId, String cursor, int limit) {}

    record CreateStudentCommand(UUID actorId, String email, String displayName, String traceId) {}

    record IssueInvitationCommand(UUID actorId, UUID studentId, String traceId) {}

    record UpdateAccountCommand(
            UUID actorId,
            UUID targetAccountId,
            AccountStatus status,
            Set<Role> roles,
            long expectedVersion,
            String traceId) {}

    record AssignCoachCommand(
            UUID actorId,
            UUID coachId,
            UUID studentId,
            Instant validFrom,
            Instant validTo,
            String traceId) {}

    record StudentSummary(
            UUID id,
            String email,
            String displayName,
            AccountStatus status,
            Instant createdAt,
            long version) {}

    record StudentPageResult(List<StudentSummary> items, String nextCursor, boolean hasMore) {}

    record InvitationIssuedResult(UUID invitationId, UUID accountId, Instant expiresAt) {}

    record AdminAccountResult(
            UUID id,
            String email,
            String displayName,
            AccountStatus status,
            Set<Role> roles,
            long version) {}

    record CoachAssignmentResult(
            UUID id,
            UUID coachId,
            UUID studentId,
            Instant validFrom,
            Instant validTo,
            Instant revokedAt) {}
}
