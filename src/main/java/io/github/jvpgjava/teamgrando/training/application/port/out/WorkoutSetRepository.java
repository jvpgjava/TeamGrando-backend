package io.github.jvpgjava.teamgrando.training.application.port.out;

import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSetRecord;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface WorkoutSetRepository {

    Optional<WorkoutSetRecord> findById(UUID id);

    Optional<WorkoutSetRecord> findBySessionAndClientId(UUID sessionId, UUID clientId);

    Optional<WorkoutSetRecord> findBySessionAndIdempotencyKey(UUID sessionId, UUID idempotencyKey);

    boolean existsActiveOrdinal(UUID sessionId, UUID prescribedExerciseId, int ordinal);

    List<WorkoutSetRecord> findActiveBySessionId(UUID sessionId);

    Map<UUID, List<WorkoutSetRecord>> findActiveBySessionIds(Collection<UUID> sessionIds);

    WorkoutSetRecord insert(WorkoutSetRecord set);

    WorkoutSetRecord updateCheckingVersion(WorkoutSetRecord set, long expectedVersion);

    WorkoutSetRecord update(WorkoutSetRecord set);
}
