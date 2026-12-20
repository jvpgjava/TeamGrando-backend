package io.github.jvpgjava.teamgrando.training.application.port.out;

import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutCorrection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface WorkoutCorrectionRepository {

    List<WorkoutCorrection> findBySessionId(UUID sessionId);

    Optional<WorkoutCorrection> findBySessionAndIdempotencyKey(UUID sessionId, UUID idempotencyKey);

    WorkoutCorrection insert(WorkoutCorrection correction);
}
