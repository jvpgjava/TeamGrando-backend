package io.github.jvpgjava.teamgrando.training.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.training.application.port.in.WorkoutSessionUseCase;
import io.github.jvpgjava.teamgrando.training.application.port.out.ExerciseRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.PlanVersionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.StudentAccessPort;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingAssignmentRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutCorrectionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutSessionRepository;
import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutSetRepository;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.AssignmentStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanDay;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.PrescribedExercise;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingAssignment;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutCorrection;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSession;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSetRecord;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class WorkoutSessionService implements WorkoutSessionUseCase {

    private final WorkoutSessionRepository sessionRepository;
    private final WorkoutSetRepository setRepository;
    private final WorkoutCorrectionRepository correctionRepository;
    private final TrainingAssignmentRepository assignmentRepository;
    private final PlanVersionRepository planVersionRepository;
    private final ExerciseRepository exerciseRepository;
    private final StudentAccessPort studentAccessPort;
    private final OutboxPublisherPort outboxPublisher;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public WorkoutSessionService(
            WorkoutSessionRepository sessionRepository,
            WorkoutSetRepository setRepository,
            WorkoutCorrectionRepository correctionRepository,
            TrainingAssignmentRepository assignmentRepository,
            PlanVersionRepository planVersionRepository,
            ExerciseRepository exerciseRepository,
            StudentAccessPort studentAccessPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.sessionRepository = sessionRepository;
        this.setRepository = setRepository;
        this.correctionRepository = correctionRepository;
        this.assignmentRepository = assignmentRepository;
        this.planVersionRepository = planVersionRepository;
        this.exerciseRepository = exerciseRepository;
        this.studentAccessPort = studentAccessPort;
        this.outboxPublisher = outboxPublisher;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public SessionDetailView startSession(StartSessionCommand command) {
        if (command.idempotencyKey() == null) {
            throw new TrainingException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para iniciar sessão de treino.");
        }
        if (command.clientId() == null) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Identificador clientId é obrigatório para idempotência de sessão.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            Optional<WorkoutSession> existingByIdem =
                    sessionRepository.findByStudentAndStartIdempotencyKey(
                            command.studentId(), command.idempotencyKey());
            if (existingByIdem.isPresent()) {
                return loadDetailView(existingByIdem.get());
            }
            Optional<WorkoutSession> existingByClient =
                    sessionRepository.findByStudentAndClientId(
                            command.studentId(), command.clientId());
            if (existingByClient.isPresent()) {
                return loadDetailView(existingByClient.get());
            }

            TrainingAssignment assignment =
                    assignmentRepository
                            .findById(command.assignmentId())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Atribuição de treino não encontrada."));
            if (!assignment.studentId().equals(command.studentId())) {
                throw new TrainingException(
                        ErrorCode.FORBIDDEN,
                        "Você não tem permissão para iniciar sessão nesta atribuição de treino.");
            }
            if (assignment.status() != AssignmentStatus.ACTIVE) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Atribuição de treino não está ativa para iniciar novas sessões.");
            }
            Instant effectiveStartedAt = command.startedAt() != null ? command.startedAt() : now;
            LocalDate sessionDate = effectiveStartedAt.atOffset(ZoneOffset.UTC).toLocalDate();
            if (sessionDate.isBefore(assignment.validFrom())
                    || (assignment.validTo() != null
                            && sessionDate.isAfter(assignment.validTo()))) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Data da sessão está fora da vigência da atribuição de treino.");
            }

            PlanVersion planVersion =
                    planVersionRepository
                            .findById(assignment.planVersionId())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Versão publicada do plano não encontrada."));
            boolean dayExists =
                    planVersion.days().stream().anyMatch(d -> d.id().equals(command.dayId()));
            if (!dayExists) {
                throw new TrainingException(
                        ErrorCode.UNPROCESSABLE_ENTITY,
                        "Dia de treino informado não pertence à versão publicada atribuída.");
            }

            WorkoutSession session =
                    WorkoutSession.start(
                            command.studentId(),
                            assignment.id(),
                            planVersion.id(),
                            command.dayId(),
                            effectiveStartedAt,
                            command.clientId(),
                            command.idempotencyKey(),
                            command.notes(),
                            now);
            WorkoutSession saved = sessionRepository.insert(session);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.studentId(),
                            "WORKOUT_SESSION_STARTED",
                            "WORKOUT_SESSION",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "assignment=" + assignment.id(),
                            command.traceId()));
            return new SessionDetailView(saved, List.of(), List.of());
        });
    }

    @Override
    public SessionPageResult listMySessions(ListMySessionsQuery query) {
        int limit = TrainingCursorCodec.normalizeLimit(query.limit());
        TrainingCursorCodec.DecodedCursor decoded = TrainingCursorCodec.decode(query.cursor());
        List<WorkoutSession> fetched =
                sessionRepository.findPage(
                        query.studentId(),
                        query.status(),
                        false,
                        query.from(),
                        query.to(),
                        null,
                        decoded != null ? decoded.createdAt() : null,
                        decoded != null ? decoded.id() : null,
                        limit + 1);
        return buildPageResult(fetched, limit);
    }

    @Override
    public SessionDetailView getMySession(UUID studentId, UUID sessionId) {
        WorkoutSession session = requireOwnedSession(studentId, sessionId);
        return loadDetailView(session);
    }

    @Override
    public WorkoutSetRecord recordSet(RecordSetCommand command) {
        if (command.idempotencyKey() == null) {
            throw new TrainingException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para registrar série.");
        }
        if (command.clientId() == null) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Identificador clientId é obrigatório para registro idempotente de série.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            WorkoutSession session =
                    requireOwnedSessionForUpdate(command.studentId(), command.sessionId());

            Optional<WorkoutSetRecord> existingByIdem =
                    setRepository.findBySessionAndIdempotencyKey(
                            session.id(), command.idempotencyKey());
            if (existingByIdem.isPresent()) {
                return existingByIdem.get();
            }
            Optional<WorkoutSetRecord> existingByClient =
                    setRepository.findBySessionAndClientId(session.id(), command.clientId());
            if (existingByClient.isPresent()) {
                return existingByClient.get();
            }

            session.ensureEditable();

            PrescribedExercise prescribed =
                    requirePrescribedExerciseInSessionDay(session, command.prescribedExerciseId());
            Exercise exercise =
                    exerciseRepository
                            .findById(prescribed.exerciseId())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Exercício prescrito não encontrado no catálogo."));

            if (setRepository.existsActiveOrdinal(
                    session.id(), prescribed.id(), command.ordinal())) {
                throw new TrainingException(
                        ErrorCode.CONFLICT,
                        "Já existe uma série ativa registrada com esta ordem para o exercício.");
            }

            WorkoutSetRecord record =
                    WorkoutSetRecord.create(
                            session.id(),
                            prescribed.id(),
                            exercise.id(),
                            exercise.modality(),
                            command.ordinal(),
                            command.reps(),
                            command.loadKg(),
                            command.loadMode(),
                            command.durationSeconds(),
                            command.rpe(),
                            command.warmup(),
                            command.skipped(),
                            command.skipReason(),
                            command.note(),
                            command.clientId(),
                            command.idempotencyKey(),
                            now);
            return setRepository.insert(record);
        });
    }

    @Override
    public WorkoutSetRecord updateSet(UpdateSetCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            WorkoutSession session =
                    requireOwnedSessionForUpdate(command.studentId(), command.sessionId());
            session.ensureEditable();

            WorkoutSetRecord set =
                    setRepository
                            .findById(command.setId())
                            .filter(s -> s.sessionId().equals(session.id()))
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Série não encontrada nesta sessão."));
            if (set.version() != command.expectedVersion()) {
                throw new TrainingException(
                        ErrorCode.STALE_VERSION,
                        "Versão da série desatualizada. Recarregue antes de atualizar.");
            }
            Exercise exercise =
                    exerciseRepository
                            .findById(set.exerciseId())
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Exercício da série não encontrado."));

            set.update(
                    exercise.modality(),
                    command.reps(),
                    command.clearReps(),
                    command.loadKg(),
                    command.clearLoadKg(),
                    command.loadMode(),
                    command.durationSeconds(),
                    command.clearDurationSeconds(),
                    command.rpe(),
                    command.clearRpe(),
                    command.warmup(),
                    command.skipped(),
                    command.skipReason(),
                    command.note(),
                    now);
            return setRepository.updateCheckingVersion(set, command.expectedVersion());
        });
    }

    @Override
    public void deleteSet(DeleteSetCommand command) {
        Instant now = timeProvider.now();
        transactionPort.runInTransaction(() -> {
            WorkoutSession session =
                    requireOwnedSessionForUpdate(command.studentId(), command.sessionId());
            session.ensureEditable();

            WorkoutSetRecord set =
                    setRepository
                            .findById(command.setId())
                            .filter(s -> s.sessionId().equals(session.id()))
                            .orElseThrow(() ->
                                    new TrainingException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Série não encontrada nesta sessão."));
            if (set.isDeleted()) {
                return;
            }
            if (set.version() != command.expectedVersion()) {
                throw new TrainingException(
                        ErrorCode.STALE_VERSION,
                        "Versão da série desatualizada. Recarregue antes de remover.");
            }
            set.markDeleted(now);
            setRepository.updateCheckingVersion(set, command.expectedVersion());
        });
    }

    @Override
    public SessionDetailView completeSession(CompleteSessionCommand command) {
        if (command.idempotencyKey() == null) {
            throw new TrainingException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para finalizar sessão.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            WorkoutSession session =
                    requireOwnedSessionForUpdate(command.studentId(), command.sessionId());
            boolean transitioned =
                    session.complete(
                            command.finishedAt(), command.notes(), command.idempotencyKey(), now);
            List<WorkoutSetRecord> sets = setRepository.findActiveBySessionId(session.id());
            if (!transitioned) {
                return new SessionDetailView(
                        session, sets, correctionRepository.findBySessionId(session.id()));
            }
            WorkoutSession saved = sessionRepository.update(session);
            long validNonWarmupSets =
                    sets.stream().filter(s -> !s.warmup() && !s.skipped()).count();

            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "WorkoutCompleted.v1",
                            1,
                            saved.id(),
                            now,
                            command.traceId(),
                            Map.of(
                                    "sessionId", saved.id().toString(),
                                    "studentId", saved.studentId().toString(),
                                    "assignmentId", saved.assignmentId().toString(),
                                    "planVersionId", saved.planVersionId().toString(),
                                    "planDayId", saved.planDayId().toString(),
                                    "revision", String.valueOf(saved.revision()),
                                    "validSets", String.valueOf(validNonWarmupSets),
                                    "finishedAt", saved.finishedAt().toString())));

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.studentId(),
                            "WORKOUT_SESSION_COMPLETED",
                            "WORKOUT_SESSION",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "validSets=" + validNonWarmupSets,
                            command.traceId()));
            return new SessionDetailView(saved, sets, List.of());
        });
    }

    @Override
    public SessionDetailView cancelSession(CancelSessionCommand command) {
        if (command.idempotencyKey() == null) {
            throw new TrainingException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para cancelar sessão.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            WorkoutSession session =
                    requireOwnedSessionForUpdate(command.studentId(), command.sessionId());
            boolean transitioned = session.cancel(command.reason(), command.idempotencyKey(), now);
            List<WorkoutSetRecord> sets = setRepository.findActiveBySessionId(session.id());
            if (!transitioned) {
                return new SessionDetailView(
                        session, sets, correctionRepository.findBySessionId(session.id()));
            }
            WorkoutSession saved = sessionRepository.update(session);
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.studentId(),
                            "WORKOUT_SESSION_CANCELED",
                            "WORKOUT_SESSION",
                            saved.id().toString(),
                            AuditOutcome.SUCCESS,
                            "canceled",
                            command.traceId()));
            return new SessionDetailView(saved, sets, List.of());
        });
    }

    @Override
    public CorrectionResult correctSession(CorrectSessionCommand command) {
        if (command.idempotencyKey() == null) {
            throw new TrainingException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para correção pós-fechamento.");
        }
        if (command.reason() == null || command.reason().isBlank()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Motivo da correção pós-fechamento é obrigatório.");
        }
        if (command.corrections() == null || command.corrections().isEmpty()) {
            throw new TrainingException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Informe ao menos um ajuste na correção pós-fechamento.");
        }
        Instant now = timeProvider.now();

        return transactionPort.executeInTransaction(() -> {
            WorkoutSession session =
                    requireOwnedSessionForUpdate(command.studentId(), command.sessionId());

            Optional<WorkoutCorrection> existing =
                    correctionRepository.findBySessionAndIdempotencyKey(
                            session.id(), command.idempotencyKey());
            if (existing.isPresent()) {
                return new CorrectionResult(
                        session, existing.get(), setRepository.findActiveBySessionId(session.id()));
            }

            if (command.expectedVersion() != null
                    && session.version() != command.expectedVersion()) {
                throw new TrainingException(
                        ErrorCode.STALE_VERSION, "Versão da sessão desatualizada para correção.");
            }

            int nextRevision = session.nextCorrectionRevision(now);
            List<String> changeSummaries = new ArrayList<>();

            for (SetCorrectionItem item : command.corrections()) {
                WorkoutSetRecord set =
                        setRepository
                                .findById(item.setId())
                                .filter(s -> s.sessionId().equals(session.id()) && !s.isDeleted())
                                .orElseThrow(() ->
                                        new TrainingException(
                                                ErrorCode.RESOURCE_NOT_FOUND,
                                                "Série alvo da correção não encontrada na"
                                                        + " sessão."));
                String before = snapshotSetState(set);
                if (item.deleteSet()) {
                    set.markDeleted(now);
                    setRepository.update(set);
                    changeSummaries.add(
                            "{\"setId\":\""
                                    + set.id()
                                    + "\",\"old\":"
                                    + before
                                    + ",\"new\":\"DELETED\"}");
                } else {
                    Exercise exercise =
                            exerciseRepository
                                    .findById(set.exerciseId())
                                    .orElseThrow(() ->
                                            new TrainingException(
                                                    ErrorCode.RESOURCE_NOT_FOUND,
                                                    "Exercício da série não encontrado."));
                    set.update(
                            exercise.modality(),
                            item.reps(),
                            item.clearReps(),
                            item.loadKg(),
                            item.clearLoadKg(),
                            item.loadMode(),
                            item.durationSeconds(),
                            item.clearDurationSeconds(),
                            item.rpe(),
                            item.clearRpe(),
                            item.warmup(),
                            item.skipped(),
                            item.skipReason(),
                            item.note(),
                            now);
                    setRepository.update(set);
                    String after = snapshotSetState(set);
                    changeSummaries.add(
                            "{\"setId\":\""
                                    + set.id()
                                    + "\",\"old\":"
                                    + before
                                    + ",\"new\":"
                                    + after
                                    + "}");
                }
            }

            WorkoutSession savedSession = sessionRepository.update(session);
            String changesJson = "[" + String.join(",", changeSummaries) + "]";
            WorkoutCorrection correction =
                    new WorkoutCorrection(
                            UUID.randomUUID(),
                            savedSession.id(),
                            command.studentId(),
                            nextRevision,
                            command.reason(),
                            command.idempotencyKey(),
                            changesJson,
                            now);
            WorkoutCorrection savedCorrection = correctionRepository.insert(correction);

            outboxPublisher.publish(
                    new DomainEventEnvelope(
                            UUID.randomUUID(),
                            "WorkoutCorrected.v1",
                            1,
                            savedSession.id(),
                            now,
                            command.traceId(),
                            Map.of(
                                    "sessionId", savedSession.id().toString(),
                                    "studentId", savedSession.studentId().toString(),
                                    "correctionId", savedCorrection.id().toString(),
                                    "revision", String.valueOf(savedSession.revision()))));

            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.studentId(),
                            "WORKOUT_SESSION_CORRECTED",
                            "WORKOUT_SESSION",
                            savedSession.id().toString(),
                            AuditOutcome.SUCCESS,
                            "revision=" + savedSession.revision(),
                            command.traceId()));

            return new CorrectionResult(
                    savedSession,
                    savedCorrection,
                    setRepository.findActiveBySessionId(savedSession.id()));
        });
    }

    @Override
    public SessionPageResult listStudentSessionsForCoach(ListStudentSessionsForCoachQuery query) {
        TrainingAccessGuard.requireCoachOrOwner(query.actorRoles(), query.mfaEnrollmentRequired());
        Instant now = timeProvider.now();
        if (!TrainingAccessGuard.isOwner(query.actorRoles())
                && !studentAccessPort.hasActiveCoachLink(query.actorId(), query.studentId(), now)) {
            throw new TrainingException(
                    ErrorCode.FORBIDDEN,
                    "Treinador sem vínculo ativo não pode consultar histórico de treinos deste"
                            + " aluno.");
        }
        int limit = TrainingCursorCodec.normalizeLimit(query.limit());
        TrainingCursorCodec.DecodedCursor decoded = TrainingCursorCodec.decode(query.cursor());
        List<WorkoutSession> fetched =
                sessionRepository.findPage(
                        query.studentId(),
                        null,
                        !query.includeCanceled(),
                        query.from(),
                        query.to(),
                        query.exerciseId(),
                        decoded != null ? decoded.createdAt() : null,
                        decoded != null ? decoded.id() : null,
                        limit + 1);
        return buildPageResult(fetched, limit);
    }

    private WorkoutSession requireOwnedSession(UUID studentId, UUID sessionId) {
        WorkoutSession session =
                sessionRepository
                        .findById(sessionId)
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Sessão de treino não encontrada."));
        if (!session.studentId().equals(studentId)) {
            throw new TrainingException(
                    ErrorCode.FORBIDDEN, "Você não possui acesso a esta sessão de treino.");
        }
        return session;
    }

    private WorkoutSession requireOwnedSessionForUpdate(UUID studentId, UUID sessionId) {
        WorkoutSession session =
                sessionRepository
                        .findByIdForUpdate(sessionId)
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Sessão de treino não encontrada."));
        if (!session.studentId().equals(studentId)) {
            throw new TrainingException(
                    ErrorCode.FORBIDDEN, "Você não possui acesso a esta sessão de treino.");
        }
        return session;
    }

    private PrescribedExercise requirePrescribedExerciseInSessionDay(
            WorkoutSession session, UUID prescribedExerciseId) {
        PlanVersion planVersion =
                planVersionRepository
                        .findById(session.planVersionId())
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Versão publicada da sessão não encontrada."));
        PlanDay day =
                planVersion.days().stream()
                        .filter(d -> d.id().equals(session.planDayId()))
                        .findFirst()
                        .orElseThrow(() ->
                                new TrainingException(
                                        ErrorCode.RESOURCE_NOT_FOUND,
                                        "Dia da versão publicada não encontrado."));
        return day.exercises().stream()
                .filter(ex -> ex.id().equals(prescribedExerciseId))
                .findFirst()
                .orElseThrow(() ->
                        new TrainingException(
                                ErrorCode.UNPROCESSABLE_ENTITY,
                                "Exercício prescrito não pertence ao dia desta sessão."));
    }

    private SessionDetailView loadDetailView(WorkoutSession session) {
        List<WorkoutSetRecord> sets = setRepository.findActiveBySessionId(session.id());
        List<WorkoutCorrection> corrections = correctionRepository.findBySessionId(session.id());
        return new SessionDetailView(session, sets, corrections);
    }

    private SessionPageResult buildPageResult(List<WorkoutSession> fetched, int limit) {
        boolean hasMore = fetched.size() > limit;
        List<WorkoutSession> page = hasMore ? fetched.subList(0, limit) : fetched;
        if (page.isEmpty()) {
            return new SessionPageResult(List.of(), null, false);
        }
        List<UUID> sessionIds = page.stream().map(WorkoutSession::id).toList();
        Map<UUID, List<WorkoutSetRecord>> setsBySession =
                setRepository.findActiveBySessionIds(sessionIds);
        List<SessionSummaryView> items =
                page.stream()
                        .map(s ->
                                new SessionSummaryView(
                                        s, setsBySession.getOrDefault(s.id(), List.of())))
                        .toList();
        String nextCursor =
                hasMore
                        ? TrainingCursorCodec.encode(
                                page.getLast().startedAt(), page.getLast().id())
                        : null;
        return new SessionPageResult(items, nextCursor, hasMore);
    }

    private static String snapshotSetState(WorkoutSetRecord set) {
        return "{\"reps\":"
                + set.reps()
                + ",\"loadKg\":"
                + set.loadKg()
                + ",\"loadMode\":\""
                + set.loadMode().name()
                + "\",\"durationSeconds\":"
                + set.durationSeconds()
                + ",\"rpe\":"
                + set.rpe()
                + ",\"warmup\":"
                + set.warmup()
                + ",\"skipped\":"
                + set.skipped()
                + "}";
    }
}
