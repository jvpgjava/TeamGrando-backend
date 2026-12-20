package io.github.jvpgjava.teamgrando.training.application.port.out;

import io.github.jvpgjava.teamgrando.training.domain.model.TrainingPlan;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TrainingPlanRepository {

    Optional<TrainingPlan> findById(UUID id);

    List<TrainingPlan> findPage(
            UUID coachId, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne);

    TrainingPlan insert(TrainingPlan plan);

    TrainingPlan update(TrainingPlan plan);
}
