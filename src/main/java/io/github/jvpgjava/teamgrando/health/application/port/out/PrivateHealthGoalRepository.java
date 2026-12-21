package io.github.jvpgjava.teamgrando.health.application.port.out;

import io.github.jvpgjava.teamgrando.health.domain.model.PrivateHealthGoal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PrivateHealthGoalRepository {

    Optional<PrivateHealthGoal> findById(UUID id);

    List<PrivateHealthGoal> findByStudentId(UUID studentId);

    PrivateHealthGoal insert(PrivateHealthGoal goal);

    PrivateHealthGoal updateCheckingVersion(PrivateHealthGoal goal, long expectedVersion);
}
