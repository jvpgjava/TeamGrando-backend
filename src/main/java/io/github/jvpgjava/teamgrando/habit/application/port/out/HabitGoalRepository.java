package io.github.jvpgjava.teamgrando.habit.application.port.out;

import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HabitGoalRepository {

    Optional<HabitGoal> findById(UUID id);

    List<HabitGoal> findByStudentId(UUID studentId);

    HabitGoal insert(HabitGoal goal);

    HabitGoal updateCheckingVersion(HabitGoal goal, long expectedVersion);
}
