package io.github.jvpgjava.teamgrando.training.application.port.out;

import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface ExerciseRepository {

    Optional<Exercise> findById(UUID id);

    Map<UUID, Exercise> findAllByIds(Collection<UUID> ids);

    List<Exercise> findPage(
            String muscleGroup,
            ExerciseModality modality,
            boolean includeArchived,
            String searchQuery,
            Instant cursorCreatedAt,
            UUID cursorId,
            int limitPlusOne);

    Exercise insert(Exercise exercise);

    Exercise updateCheckingVersion(Exercise exercise, long expectedVersion);
}
