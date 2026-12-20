package io.github.jvpgjava.teamgrando.training.application.port.in;

import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface ExerciseCatalogUseCase {

    ExercisePageResult listExercises(ListExercisesQuery query);

    Exercise createExercise(CreateExerciseCommand command);

    Exercise updateExercise(UpdateExerciseCommand command);

    record ListExercisesQuery(
            String muscleGroup,
            ExerciseModality modality,
            boolean includeArchived,
            String searchQuery,
            String cursor,
            int limit) {}

    record ExercisePageResult(List<Exercise> items, String nextCursor, boolean hasMore) {}

    record CreateExerciseCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            String name,
            String muscleGroup,
            ExerciseModality modality,
            ExerciseUnit unit,
            String instructions,
            String accessibilityCaption,
            String mediaSource,
            String mediaLicense,
            UUID mediaAssetId,
            boolean mediaRequired,
            String traceId) {}

    record UpdateExerciseCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID exerciseId,
            String name,
            String muscleGroup,
            ExerciseModality modality,
            ExerciseUnit unit,
            String instructions,
            String accessibilityCaption,
            String mediaSource,
            String mediaLicense,
            UUID mediaAssetId,
            boolean clearMediaAsset,
            Boolean mediaRequired,
            Boolean archived,
            long expectedVersion,
            String traceId) {}
}
