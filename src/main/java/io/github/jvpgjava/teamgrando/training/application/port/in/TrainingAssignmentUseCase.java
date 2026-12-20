package io.github.jvpgjava.teamgrando.training.application.port.in;

import io.github.jvpgjava.teamgrando.training.domain.model.AssignmentStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.ReplacementPolicy;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingAssignment;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface TrainingAssignmentUseCase {

    AssignmentDetailView createAssignment(CreateAssignmentCommand command);

    AssignmentDetailView updateAssignment(UpdateAssignmentCommand command);

    AssignmentPageResult listMyTrainingPlans(ListMyTrainingPlansQuery query);

    record CreateAssignmentCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID studentId,
            UUID planVersionId,
            LocalDate validFrom,
            LocalDate validTo,
            ReplacementPolicy replacementPolicy,
            String notes,
            UUID idempotencyKey,
            String traceId) {}

    record UpdateAssignmentCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID assignmentId,
            LocalDate validFrom,
            LocalDate validTo,
            boolean clearValidTo,
            AssignmentStatus status,
            String notes,
            long expectedVersion,
            String traceId) {}

    record ListMyTrainingPlansQuery(UUID studentId, boolean activeOnly, String cursor, int limit) {}

    record AssignmentDetailView(
            TrainingAssignment assignment,
            PlanVersion planVersion,
            Map<UUID, Exercise> exercisesById) {}

    record AssignmentPageResult(
            List<AssignmentDetailView> items, String nextCursor, boolean hasMore) {}
}
