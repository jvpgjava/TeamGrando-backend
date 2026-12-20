package io.github.jvpgjava.teamgrando.training.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingPlanUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseMediaReadPort;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.PlanVersionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingPlanRepository;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanDay;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersionStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.PrescribedExercise;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingPlan;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class TrainingPlanService implements TrainingPlanUseCase {

    private final TrainingPlanRepository planRepository;
    private final PlanVersionRepository versionRepository;
    private final ExerciseRepository exerciseRepository;
    private final ExerciseMediaReadPort mediaReadPort;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public TrainingPlanService(
            TrainingPlanRepository planRepository,
            PlanVersionRepository versionRepository,
            ExerciseRepository exerciseRepository,
            ExerciseMediaReadPort mediaReadPort,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.planRepository = planRepository;
        this.versionRepository = versionRepository;
        this.exerciseRepository = exerciseRepository;
        this.mediaReadPort = mediaReadPort;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public PlanPageResult listPlans(ListPlansQuery query) {
        TrainingAccessGuard.requireCoachOrOwner(query.actorRoles(), query.mfaEnrollmentRequired());
        UUID effectiveCoachId;
        if (TrainingAccessGuard.isOwner(query.actorRoles())) {
            effectiveCoachId = query.filterCoachId();
        } else {
            if (query.filterCoachId() != null && !query.filterCoachId().equals(query.actorId())) {
                throw new TrainingException(
                        ErrorCode.FORBIDDEN,
                        "Treinador não pode consultar planos de outro treinador.");
            }
            effectiveCoachId = query.actorId();
        }

        int limit = TrainingCursorCodec.normalizeLimit(query.limit());
        TrainingCursorCodec.DecodedCursor decoded = TrainingCursorCodec.decode(query.cursor());
        List<TrainingPlan> fetched =
                planRepository.findPage(
                        effectiveCoachId,
                        decoded != null ? decoded.createdAt() : null,
                        decoded != null ? decoded.id() : null,
                        limit + 1);
        boolean hasMore = fetched.size() > limit;
        List<TrainingPlan> page = hasMore ? fetched.subList(0, limit) : fetched;
        List<UUID> planIds = page.stream().map(TrainingPlan::id).toList();

        Map<UUID, UUID> draftIds = new HashMap<>();
        Map<UUID, Integer> latestPublished = new HashMap<>();
        for (PlanVersion summary : versionRepository.findPublishedSummariesByPlanIds(planIds)) {
            if (summary.status() == PlanVersionStatus.DRAFT) {
                draftIds.put(summary.planId(), summary.id());
            } else if (summary.status() == PlanVersionStatus.PUBLISHED) {
                latestPublished.merge(summary.planId(), summary.versionNumber(), Math::max);
            }
        }

        List<PlanSummaryResult> items =
                page.stream()
                        .map(p ->
                                new PlanSummaryResult(
                                        p, draftIds.get(p.id()), latestPublished.get(p.id())))
                        .toList();
        String nextCursor =
                hasMore
                        ? TrainingCursorCodec.encode(
                                page.getLast().createdAt(), page.getLast().id())
                        : null;
        return new PlanPageResult(items, nextCursor, hasMore);
    }

    @Override
    public PlanSummaryResult createPlan(CreatePlanCommand command) {
        TrainingAccessGuard.requireCoachOrOwner(
                command.actorRoles(), command.mfaEnrollmentRequired());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            TrainingPlan plan =
                    TrainingPlan.create(
                            command.actorId(), command.title(), command.description(), now);
            TrainingPlan savedPlan = planRepository.insert(plan);
            PlanVersion draft =
                    PlanVersion.createInitialDraft(
                            savedPlan.id(),
                            savedPlan.title(),
                            savedPlan.description(),
                            command.actorId(),
                            now);
            PlanVersion savedDraft = versionRepository.insert(draft);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actorId(),
                            "TRAINING_PLAN_CREATED",
                            "TRAINING_PLAN",
                            savedPlan.id().toString(),
                            AuditOutcome.SUCCESS,
                            "draft=" + savedDraft.id(),
                            command.traceId()));
            return new PlanSummaryResult(savedPlan, savedDraft.id(), null);
        });
    }

    @Override
    public PlanVersionView getDraft(GetDraftQuery query) {
        TrainingPlan plan =
                requireAccessiblePlan(
                        query.planId(),
                        query.actorId(),
                        query.actorRoles(),
                        query.mfaEnrollmentRequired());
        PlanVersion draft =
                versionRepository
                        .findDraftByPlanId(plan.id())
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Rascunho do plano não encontrado."));
        return buildVersionView(plan, draft);
    }

    @Override
    public PlanVersionView updateDraft(UpdateDraftCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            TrainingPlan plan =
                    requireAccessiblePlan(
                            command.planId(),
                            command.actorId(),
                            command.actorRoles(),
                            command.mfaEnrollmentRequired());
            PlanVersion draft =
                    versionRepository
                            .findDraftByPlanId(plan.id())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Rascunho do plano não encontrado."));
            if (draft.version() != command.expectedVersion()) {
                throw new TrainingException(
                        ErrorCode.STALE_VERSION,
                        "Versão do rascunho desatualizada. Recarregue antes de salvar.");
            }

            List<PlanDay> updatedDays = buildAndValidateDays(command.days());
            Map<UUID, Exercise> exercisesById = loadAndValidateDraftExercises(updatedDays);

            draft.updateDraft(command.title(), command.description(), updatedDays, now);
            if (command.title() != null || command.description() != null) {
                plan.updateMetadata(command.title(), command.description(), now);
                planRepository.update(plan);
            }
            PlanVersion savedDraft =
                    versionRepository.updateDraftCheckingVersion(draft, command.expectedVersion());
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actorId(),
                            "TRAINING_PLAN_DRAFT_UPDATED",
                            "TRAINING_PLAN_VERSION",
                            savedDraft.id().toString(),
                            AuditOutcome.SUCCESS,
                            "v" + savedDraft.version(),
                            command.traceId()));
            return new PlanVersionView(plan, savedDraft, exercisesById);
        });
    }

    @Override
    public PlanVersionView publishPlan(PublishPlanCommand command) {
        if (command.idempotencyKey() == null) {
            throw new TrainingException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para publicar o plano.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            TrainingPlan plan =
                    requireAccessiblePlan(
                            command.planId(),
                            command.actorId(),
                            command.actorRoles(),
                            command.mfaEnrollmentRequired());

            Optional<PlanVersion> existingByKey =
                    versionRepository.findByPlanIdAndPublishIdempotencyKey(
                            plan.id(), command.idempotencyKey());
            if (existingByKey.isPresent()) {
                return buildVersionView(plan, existingByKey.get());
            }

            PlanVersion draft =
                    versionRepository
                            .findDraftByPlanId(plan.id())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Rascunho do plano não encontrado."));
            Map<UUID, Exercise> exercisesById = loadAndValidateExercisesForPublication(draft);

            int nextVersionNumber = versionRepository.findMaxPublishedVersionNumber(plan.id()) + 1;
            PlanVersion published =
                    draft.createPublishedSnapshot(
                            nextVersionNumber, command.idempotencyKey(), command.actorId(), now);
            PlanVersion savedPublished = versionRepository.insert(published);

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actorId(),
                            "TRAINING_PLAN_PUBLISHED",
                            "TRAINING_PLAN_VERSION",
                            savedPublished.id().toString(),
                            AuditOutcome.SUCCESS,
                            "plan=" + plan.id() + ",version=" + savedPublished.versionNumber(),
                            command.traceId()));
            return new PlanVersionView(plan, savedPublished, exercisesById);
        });
    }

    private TrainingPlan requireAccessiblePlan(
            UUID planId, UUID actorId, Set<String> roles, boolean mfaEnrollmentRequired) {
        TrainingAccessGuard.requireCoachOrOwner(roles, mfaEnrollmentRequired);
        TrainingPlan plan =
                planRepository
                        .findById(planId)
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Plano de treino não encontrado."));
        TrainingAccessGuard.requirePlanAccess(
                actorId, roles, mfaEnrollmentRequired, plan.coachId());
        return plan;
    }

    private List<PlanDay> buildAndValidateDays(List<DayInput> inputs) {
        if (inputs == null) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY, "Lista de dias do plano é obrigatória.");
        }
        return inputs.stream()
                .map(day -> {
                    List<PrescribedExercise> prescribed =
                            (day.exercises() == null
                                            ? List.<PrescribedExerciseInput>of()
                                            : day.exercises())
                                    .stream()
                                            .map(ex ->
                                                    new PrescribedExercise(
                                                            UUID.randomUUID(),
                                                            ex.exerciseId(),
                                                            ex.ordinal(),
                                                            ex.targetSets(),
                                                            ex.repMin(),
                                                            ex.repMax(),
                                                            ex.durationSeconds(),
                                                            ex.restSeconds(),
                                                            ex.loadHint(),
                                                            ex.notes()))
                                            .toList();
                    return new PlanDay(
                            UUID.randomUUID(), day.ordinal(), day.name(), day.notes(), prescribed);
                })
                .toList();
    }

    private Map<UUID, Exercise> loadAndValidateDraftExercises(List<PlanDay> days) {
        Set<UUID> exerciseIds = collectExerciseIds(days);
        if (exerciseIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Exercise> exercises = exerciseRepository.findAllByIds(exerciseIds);
        for (PlanDay day : days) {
            for (PrescribedExercise prescribed : day.exercises()) {
                Exercise exercise = exercises.get(prescribed.exerciseId());
                if (exercise == null) {
                    throw new TrainingException(
                            ErrorCode.UNPROCESSABLE_ENTITY,
                            "Exercício informado não existe no catálogo.");
                }
                if (exercise.archived()) {
                    throw new TrainingException(
                            ErrorCode.UNPROCESSABLE_ENTITY,
                            "Exercício arquivado não pode ser adicionado em novo rascunho.");
                }
                prescribed.validateAgainstModality(exercise.modality());
            }
        }
        return exercises;
    }

    private Map<UUID, Exercise> loadAndValidateExercisesForPublication(PlanVersion draft) {
        Set<UUID> exerciseIds = collectExerciseIds(draft.days());
        Map<UUID, Exercise> exercises = exerciseRepository.findAllByIds(exerciseIds);
        for (PlanDay day : draft.days()) {
            for (PrescribedExercise prescribed : day.exercises()) {
                Exercise exercise = exercises.get(prescribed.exerciseId());
                if (exercise == null) {
                    throw new TrainingException(
                            ErrorCode.UNPROCESSABLE_ENTITY,
                            "Exercício prescrito não encontrado no catálogo.");
                }
                prescribed.validateAgainstModality(exercise.modality());
                validateExerciseMediaForPublication(exercise);
            }
        }
        return exercises;
    }

    private void validateExerciseMediaForPublication(Exercise exercise) {
        if (exercise.mediaAssetId() == null) {
            if (exercise.mediaRequired()) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Publicação bloqueada: exercício exige mídia READY antes da publicação.");
            }
            return;
        }
        ExerciseMediaReadPort.MediaSnapshot media =
                mediaReadPort
                        .findById(exercise.mediaAssetId())
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.UNPROCESSABLE_ENTITY,
                                        "Publicação bloqueada: mídia vinculada ao exercício não"
                                                + " encontrada."));
        if (exercise.mediaRequired() && !media.isReady()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Publicação bloqueada: mídia obrigatória do exercício ainda não está READY.");
        }
        if ("REJECTED".equals(media.status()) || "DELETED".equals(media.status())) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Publicação bloqueada: mídia vinculada ao exercício foi rejeitada ou"
                            + " removida.");
        }
    }

    private PlanVersionView buildVersionView(TrainingPlan plan, PlanVersion version) {
        Set<UUID> exerciseIds = collectExerciseIds(version.days());
        Map<UUID, Exercise> exercises =
                exerciseIds.isEmpty() ? Map.of() : exerciseRepository.findAllByIds(exerciseIds);
        return new PlanVersionView(plan, version, exercises);
    }

    private static Set<UUID> collectExerciseIds(List<PlanDay> days) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (PlanDay day : days) {
            for (PrescribedExercise prescribed : day.exercises()) {
                ids.add(prescribed.exerciseId());
            }
        }
        return ids;
    }
}
