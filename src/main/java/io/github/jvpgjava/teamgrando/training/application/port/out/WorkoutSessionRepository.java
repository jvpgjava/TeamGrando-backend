package io.github.jvpgjava.teamgrando.training.application.port.out;

import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSession;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSessionStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkoutSessionRepository {

    Optional<WorkoutSession> findById(UUID id);

    Optional<WorkoutSession> findByIdForUpdate(UUID id);

    Optional<WorkoutSession> findByStudentAndClientId(UUID studentId, UUID clientId);

    Optional<WorkoutSession> findByStudentAndStartIdempotencyKey(
            UUID studentId, UUID idempotencyKey);

    List<WorkoutSession> findPage(
            UUID studentId,
            WorkoutSessionStatus status,
            boolean excludeCanceled,
            Instant from,
            Instant to,
            UUID exerciseId,
            Instant cursorStartedAt,
            UUID cursorId,
            int limitPlusOne);

    WorkoutSession insert(WorkoutSession session);

    WorkoutSession update(WorkoutSession session);
}
