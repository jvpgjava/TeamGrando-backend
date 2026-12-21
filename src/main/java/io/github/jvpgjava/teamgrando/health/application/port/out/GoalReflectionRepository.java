package io.github.jvpgjava.teamgrando.health.application.port.out;

import io.github.jvpgjava.teamgrando.health.domain.model.GoalReflection;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface GoalReflectionRepository {

    Optional<GoalReflection> findByGoalAndIdempotencyKey(UUID goalId, UUID idempotencyKey);

    Map<UUID, ReflectionStats> summarizeByStudent(UUID studentId);

    GoalReflection insert(GoalReflection reflection);

    record ReflectionStats(long count, LocalDate lastReflectionDate) {}
}
