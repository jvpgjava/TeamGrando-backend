package io.github.jvpgjava.teamgrando.habit.application.port.out;

import io.github.jvpgjava.teamgrando.habit.domain.model.HabitAppeal;
import java.util.Optional;
import java.util.UUID;

public interface HabitAppealRepository {

    Optional<HabitAppeal> findById(UUID id);

    Optional<HabitAppeal> findByCheckinAndOpenIdempotencyKey(UUID checkinId, UUID idempotencyKey);

    boolean existsOpenAppealForCheckin(UUID checkinId);

    HabitAppeal insert(HabitAppeal appeal);

    HabitAppeal update(HabitAppeal appeal);
}
