package io.github.jvpgjava.teamgrando.habit.application.port.out;

import io.github.jvpgjava.teamgrando.habit.domain.model.CheckinStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitCheckin;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HabitCheckinRepository {

    Optional<HabitCheckin> findById(UUID id);

    Optional<HabitCheckin> findByIdForUpdate(UUID id);

    Optional<HabitCheckin> findByStudentAndIdempotencyKey(UUID studentId, UUID idempotencyKey);

    Optional<HabitCheckin> findByGoalAndPeriodKey(UUID goalId, String periodKey);

    boolean existsPreviousHashForStudent(UUID studentId, String sha256);

    List<HabitCheckin> findByStudentPage(
            UUID studentId,
            UUID goalId,
            Instant cursorSubmittedAt,
            UUID cursorId,
            int limitPlusOne);

    List<HabitCheckin> findReviewQueuePage(
            CheckinStatus status,
            UUID coachFilterId,
            Instant now,
            Instant cursorSubmittedAt,
            UUID cursorId,
            int limitPlusOne);

    HabitCheckin insert(HabitCheckin checkin);

    HabitCheckin update(HabitCheckin checkin);
}
