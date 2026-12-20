package io.github.jvpgjava.teamgrando.progression.application.port.out;

import io.github.jvpgjava.teamgrando.progression.domain.model.CompletedSetSample;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProgressionSourcePort {

    List<CompletedSetSample> findCompletedSetSamples(
            UUID studentId, UUID exerciseId, LocalDate from, LocalDate to);

    Optional<ExerciseMeta> findExerciseMeta(UUID exerciseId);

    record ExerciseMeta(UUID id, String name, String modality) {}
}
