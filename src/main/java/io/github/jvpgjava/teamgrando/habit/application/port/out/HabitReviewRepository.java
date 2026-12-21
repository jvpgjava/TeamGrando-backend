package io.github.jvpgjava.teamgrando.habit.application.port.out;

import io.github.jvpgjava.teamgrando.habit.domain.model.HabitReview;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HabitReviewRepository {

    List<HabitReview> findByCheckinId(UUID checkinId);

    Optional<HabitReview> findLatestByCheckinId(UUID checkinId);

    Optional<HabitReview> findByCheckinAndIdempotencyKey(UUID checkinId, UUID idempotencyKey);

    HabitReview insert(HabitReview review);
}
