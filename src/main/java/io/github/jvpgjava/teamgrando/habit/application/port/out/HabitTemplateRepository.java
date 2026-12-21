package io.github.jvpgjava.teamgrando.habit.application.port.out;

import io.github.jvpgjava.teamgrando.habit.domain.model.HabitTemplate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HabitTemplateRepository {

    List<HabitTemplate> findActive();

    Optional<HabitTemplate> findById(UUID id);

    boolean existsByCode(String code);

    HabitTemplate insert(HabitTemplate template);
}
