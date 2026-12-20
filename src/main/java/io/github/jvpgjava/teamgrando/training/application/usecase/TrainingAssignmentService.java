package io.github.jvpgjava.teamgrando.training.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.training.application.port.in.TrainingAssignmentUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.PlanVersionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.StudentAccessPort;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingAssignmentRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingPlanRepository;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanDay;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersionStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.PrescribedExercise;
import io.github.jvpgjava.teamgrando.training.domain.model.ReplacementPolicy;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingAssignment;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingPlan;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class TrainingAssignmentService implements TrainingAssignmentUseCase {

    private final TrainingAssignmentRepository assignmentRepository;
    private final PlanVersionRepository planVersionRepository;
    private final TrainingPlanRepository planRepository;
    private final ExerciseRepository exerciseRepository;
    private final StudentAccessPort studentAccessPort;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public TrainingAssignmentService(
            TrainingAssignmentRepository assignmentRepository,
            PlanVersionRepository planVersionRepository,
            TrainingPlanRepository planRepository,
            ExerciseRepository exerciseRepository,
            StudentAccessPort studentAccessPort,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.assignmentRepository = assignmentRepository;
        this.planVersionRepository = planVersionRepository;
        this.planRepository = planRepository;
        this.exerciseRepository = exerciseRepository;
        this.studentAccessPort = studentAccessPort;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public AssignmentDetailView createAssignment(CreateAssignmentCommand command) {
        TrainingAccessGuard.requireCoachOrOwner(
                command.actorRoles(), command.mfaEnrollmentRequired());
        if (command.idempotencyKey() == null) {
            throw new TrainingException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para criar atribuição.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Optional<TrainingAssignment> existing =
                    assignmentRepository.findByCoachAndIdempotencyKey(
                            command.actorId(), command.idempotencyKey());
            if (existing.isPresent()) {
                return buildDetailView(existing.get());
            }

            if (!studentAccessPort.isActiveStudent(command.studentId())) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Aluno informado não existe ou não está ativo.");
            }
            if (!TrainingAccessGuard.isOwner(command.actorRoles())
                    && !studentAccessPort.hasActiveCoachLink(
                            command.actorId(), command.studentId(), now)) {
                throw new TrainingException(
                        ErrorCode.FORBIDDEN,
                        "Treinador não possui vínculo ativo com o aluno informado.");
            }

            PlanVersion planVersion =
                    planVersionRepository
                            .findById(command.planVersionId())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Versão de plano de treino não encontrada."));
            if (planVersion.status() != PlanVersionStatus.PUBLISHED) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Somente versões publicadas podem ser atribuídas a alunos.");
            }
            TrainingPlan plan =
                    planRepository
                            .findById(planVersion.planId())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Plano de treino não encontrado."));
            TrainingAccessGuard.requirePlanAccess(
                    command.actorId(),
                    command.actorRoles(),
                    command.mfaEnrollmentRequired(),
                    plan.coachId());

            ReplacementPolicy policy =
                    command.replacementPolicy() != null
                            ? command.replacementPolicy()
                            : ReplacementPolicy.SUPERSEDE_OVERLAPPING;
            if (policy == ReplacementPolicy.SUPERSEDE_OVERLAPPING) {
                List<TrainingAssignment> active =
                        assignmentRepository.findActiveByStudentId(command.studentId());
                for (TrainingAssignment current : active) {
                    if (current.overlaps(command.validFrom(), command.validTo())) {
                        current.supersede(now);
                        assignmentRepository.update(current);
                    }
                }
            }

            TrainingAssignment created =
                    TrainingAssignment.create(
                            command.studentId(),
                            command.actorId(),
                            planVersion.id(),
                            command.validFrom(),
                            command.validTo(),
                            command.notes(),
                            command.idempotencyKey(),
                            now);
            TrainingAssignment saved = assignmentRepository.insert(created);

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actorId(),
                            "TRAINING_ASSIGNMENT_CREATED",
                            "TRAINING_ASSIGNMENT",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "student=" + saved.studentId() + ",version=" + planVersion.id(),
                            command.traceId()));
            return buildDetailView(saved, planVersion);
        });
    }

    @Override
    public AssignmentDetailView updateAssignment(UpdateAssignmentCommand command) {
        TrainingAccessGuard.requireCoachOrOwner(
                command.actorRoles(), command.mfaEnrollmentRequired());
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            TrainingAssignment assignment =
                    assignmentRepository
                            .findById(command.assignmentId())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Atribuição de treino não encontrada."));
            if (!TrainingAccessGuard.isOwner(command.actorRoles())) {
                boolean isOwnerCoach = command.actorId().equals(assignment.coachId());
                boolean hasActiveLink =
                        studentAccessPort.hasActiveCoachLink(
                                command.actorId(), assignment.studentId(), now);
                if (!isOwnerCoach || !hasActiveLink) {
                    throw new TrainingException(
                            ErrorCode.FORBIDDEN,
                            "Treinador sem vínculo ativo ou permissão para alterar esta"
                                    + " atribuição.");
                }
            }
            if (assignment.version() != command.expectedVersion()) {
                throw new TrainingException(
                        ErrorCode.STALE_VERSION,
                        "Versão da atribuição desatualizada. Recarregue antes de salvar.");
            }
            assignment.update(
                    command.validFrom(),
                    command.validTo(),
                    command.clearValidTo(),
                    command.status(),
                    command.notes(),
                    now);
            TrainingAssignment saved =
                    assignmentRepository.updateCheckingVersion(
                            assignment, command.expectedVersion());
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.actorId(),
                            "TRAINING_ASSIGNMENT_UPDATED",
                            "TRAINING_ASSIGNMENT",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "status=" + saved.status(),
                            command.traceId()));
            return buildDetailView(saved);
        });
    }

    @Override
    public AssignmentPageResult listMyTrainingPlans(ListMyTrainingPlansQuery query) {
        int limit = TrainingCursorCodec.normalizeLimit(query.limit());
        TrainingCursorCodec.DecodedCursor decoded = TrainingCursorCodec.decode(query.cursor());
        List<TrainingAssignment> fetched =
                assignmentRepository.findByStudentPage(
                        query.studentId(),
                        query.activeOnly(),
                        decoded != null ? decoded.createdAt() : null,
                        decoded != null ? decoded.id() : null,
                        limit + 1);
        boolean hasMore = fetched.size() > limit;
        List<TrainingAssignment> page = hasMore ? fetched.subList(0, limit) : fetched;

        if (page.isEmpty()) {
            return new AssignmentPageResult(List.of(), null, false);
        }

        Set<UUID> versionIds = new LinkedHashSet<>();
        for (TrainingAssignment assignment : page) {
            versionIds.add(assignment.planVersionId());
        }
        Map<UUID, PlanVersion> versionsById = planVersionRepository.findAllByIds(versionIds);

        Set<UUID> exerciseIds = new LinkedHashSet<>();
        for (PlanVersion pv : versionsById.values()) {
            for (PlanDay day : pv.days()) {
                for (PrescribedExercise prescribed : day.exercises()) {
                    exerciseIds.add(prescribed.exerciseId());
                }
            }
        }
        Map<UUID, Exercise> exercisesById =
                exerciseIds.isEmpty() ? Map.of() : exerciseRepository.findAllByIds(exerciseIds);

        List<AssignmentDetailView> items =
                page.stream()
                        .map(a -> {
                            PlanVersion pv = versionsById.get(a.planVersionId());
                            return new AssignmentDetailView(a, pv, exercisesById);
                        })
                        .toList();
        String nextCursor =
                hasMore
                        ? TrainingCursorCodec.encode(
                                page.getLast().createdAt(), page.getLast().id())
                        : null;
        return new AssignmentPageResult(items, nextCursor, hasMore);
    }

    private AssignmentDetailView buildDetailView(TrainingAssignment assignment) {
        PlanVersion planVersion =
                planVersionRepository
                        .findById(assignment.planVersionId())
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Versão de plano não encontrada."));
        return buildDetailView(assignment, planVersion);
    }

    private AssignmentDetailView buildDetailView(
            TrainingAssignment assignment, PlanVersion planVersion) {
        Set<UUID> exerciseIds = new LinkedHashSet<>();
        for (PlanDay day : planVersion.days()) {
            for (PrescribedExercise prescribed : day.exercises()) {
                exerciseIds.add(prescribed.exerciseId());
            }
        }
        Map<UUID, Exercise> exercisesById =
                exerciseIds.isEmpty() ? Map.of() : exerciseRepository.findAllByIds(exerciseIds);
        return new AssignmentDetailView(assignment, planVersion, exercisesById);
    }
}
