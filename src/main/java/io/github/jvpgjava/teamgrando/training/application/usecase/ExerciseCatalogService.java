package io.github.jvpgjava.teamgrando.training.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.training.application.port.in.ExerciseCatalogUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseMediaReadPort;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseRepository;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ExerciseCatalogService implements ExerciseCatalogUseCase {

    private final ExerciseRepository exerciseRepository;
    private final ExerciseMediaReadPort mediaReadPort;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public ExerciseCatalogService(
            ExerciseRepository exerciseRepository,
            ExerciseMediaReadPort mediaReadPort,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.exerciseRepository = exerciseRepository;
        this.mediaReadPort = mediaReadPort;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public ExercisePageResult listExercises(ListExercisesQuery query) {
        int limit = TrainingCursorCodec.normalizeLimit(query.limit());
        TrainingCursorCodec.DecodedCursor decoded = TrainingCursorCodec.decode(query.cursor());
        List<Exercise> fetched =
                exerciseRepository.findPage(
                        normalizeFilter(query.muscleGroup()),
                        query.modality(),
                        query.includeArchived(),
                        normalizeFilter(query.searchQuery()),
                        decoded != null ? decoded.createdAt() : null,
                        decoded != null ? decoded.id() : null,
                        limit + 1);
        boolean hasMore = fetched.size() > limit;
        List<Exercise> page = hasMore ? fetched.subList(0, limit) : fetched;
        String nextCursor =
                hasMore
                        ? TrainingCursorCodec.encode(
                                page.getLast().createdAt(), page.getLast().id())
                        : null;
        return new ExercisePageResult(List.copyOf(page), nextCursor, hasMore);
    }

    @Override
    public Exercise createExercise(CreateExerciseCommand command) {
        TrainingAccessGuard.requireCoachOrOwner(
                command.actorRoles(), command.mfaEnrollmentRequired());
        validateMediaReference(command.mediaAssetId());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Exercise exercise =
                    Exercise.create(
                            command.name(),
                            command.muscleGroup(),
                            command.modality(),
                            command.unit(),
                            command.instructions(),
                            command.accessibilityCaption(),
                            command.mediaSource(),
                            command.mediaLicense(),
                            command.mediaAssetId(),
                            command.mediaRequired(),
                            command.actorId(),
                            now);
            Exercise saved = exerciseRepository.insert(exercise);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actorId(),
                            "EXERCISE_CREATED",
                            "TRAINING_EXERCISE",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            saved.modality().name(),
                            command.traceId()));
            return saved;
        });
    }

    @Override
    public Exercise updateExercise(UpdateExerciseCommand command) {
        TrainingAccessGuard.requireCoachOrOwner(
                command.actorRoles(), command.mfaEnrollmentRequired());
        if (!command.clearMediaAsset() && command.mediaAssetId() != null) {
            validateMediaReference(command.mediaAssetId());
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Exercise exercise =
                    exerciseRepository
                            .findById(command.exerciseId())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Exercício não encontrado."));
            if (exercise.version() != command.expectedVersion()) {
                throw new TrainingException(
                        ErrorCode.STALE_VERSION,
                        "Versão do exercício desatualizada. Recarregue antes de salvar.");
            }
            exercise.update(
                    command.name(),
                    command.muscleGroup(),
                    command.modality(),
                    command.unit(),
                    command.instructions(),
                    command.accessibilityCaption(),
                    command.mediaSource(),
                    command.mediaLicense(),
                    command.mediaAssetId(),
                    command.clearMediaAsset(),
                    command.mediaRequired(),
                    command.archived(),
                    now);
            Exercise saved =
                    exerciseRepository.updateCheckingVersion(exercise, command.expectedVersion());
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actorId(),
                            saved.archived() ? "EXERCISE_ARCHIVED" : "EXERCISE_UPDATED",
                            "TRAINING_EXERCISE",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "v" + saved.version(),
                            command.traceId()));
            return saved;
        });
    }

    private void validateMediaReference(UUID mediaAssetId) {
        if (mediaAssetId == null) {
            return;
        }
        ExerciseMediaReadPort.MediaSnapshot media =
                mediaReadPort
                        .findById(mediaAssetId)
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.UNPROCESSABLE_ENTITY,
                                        "Mídia informada não encontrada."));
        if ("REJECTED".equals(media.status()) || "DELETED".equals(media.status())) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Mídia rejeitada ou removida não pode ser vinculada ao exercício.");
        }
    }

    private static String normalizeFilter(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
