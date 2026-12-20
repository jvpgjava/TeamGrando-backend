package io.github.jvpgjava.teamgrando.training.application.port.out;

import io.github.jvpgjava.teamgrando.training.domain.model.TrainingAssignment;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TrainingAssignmentRepository {

    Optional<TrainingAssignment> findById(UUID id);

    Optional<TrainingAssignment> findByCoachAndIdempotencyKey(UUID coachId, UUID idempotencyKey);

    List<TrainingAssignment> findActiveByStudentId(UUID studentId);

    List<TrainingAssignment> findByStudentPage(
            UUID studentId,
            boolean activeOnly,
            Instant cursorCreatedAt,
            UUID cursorId,
            int limitPlusOne);

    TrainingAssignment insert(TrainingAssignment assignment);

    TrainingAssignment update(TrainingAssignment assignment);

    TrainingAssignment updateCheckingVersion(TrainingAssignment assignment, long expectedVersion);
}
