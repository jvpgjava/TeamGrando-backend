package io.github.jvpgjava.teamgrando.training;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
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
import io.github.jvpgjava.teamgrando.training.application.usecase.WorkoutSessionService;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.Exercise;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseModality;
import io.github.jvpgjava.teamgrando.training.domain.model.ExerciseUnit;
import io.github.jvpgjava.teamgrando.training.domain.model.LoadMode;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanDay;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersionStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.PrescribedExercise;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingAssignment;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutCorrection;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSession;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSessionStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSetRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class WorkoutExecutionDomainAndApplicationTest {

    @Test
    void domainValidatesNullVsZeroLoadPerSideNormalizationTimeModalityAndStateTransitions() {
        Instant now = Instant.parse("2026-12-19T22:30:00Z");
        UUID sessionId = UUID.randomUUID();
        UUID peId = UUID.randomUUID();
        UUID exId = UUID.randomUUID();

        // Distinguish null (unknown) vs 0.00 (no external load)
        WorkoutSetRecord unknownLoad =
                WorkoutSetRecord.create(
                        sessionId,
                        peId,
                        exId,
                        ExerciseModality.BODYWEIGHT,
                        1,
                        12,
                        null,
                        LoadMode.BODYWEIGHT_ONLY,
                        null,
                        new BigDecimal("8.0"),
                        false,
                        false,
                        null,
                        null,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        now);
        assertThat(unknownLoad.loadKg()).isNull();
        assertThat(unknownLoad.normalizedTotalLoadKg()).isNull();

        WorkoutSetRecord zeroLoad =
                WorkoutSetRecord.create(
                        sessionId,
                        peId,
                        exId,
                        ExerciseModality.EXTERNAL_WEIGHT,
                        2,
                        0,
                        BigDecimal.ZERO,
                        LoadMode.TOTAL,
                        null,
                        null,
                        false,
                        false,
                        null,
                        "Tentativa sem carga",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        now);
        assertThat(zeroLoad.loadKg()).isEqualByComparingTo("0.00");
        assertThat(zeroLoad.reps()).isZero();

        // PER_SIDE normalizes x2; PER_SIDE with null load rejected
        WorkoutSetRecord perSide =
                WorkoutSetRecord.create(
                        sessionId,
                        peId,
                        exId,
                        ExerciseModality.EXTERNAL_WEIGHT,
                        3,
                        10,
                        new BigDecimal("20.00"),
                        LoadMode.PER_SIDE,
                        null,
                        new BigDecimal("8.5"),
                        false,
                        false,
                        null,
                        null,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        now);
        assertThat(perSide.normalizedTotalLoadKg()).isEqualByComparingTo("40.00");

        assertThatThrownBy(() ->
                        WorkoutSetRecord.create(
                                sessionId,
                                peId,
                                exId,
                                ExerciseModality.EXTERNAL_WEIGHT,
                                4,
                                10,
                                null,
                                LoadMode.PER_SIDE,
                                null,
                                null,
                                false,
                                false,
                                null,
                                null,
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Negative load, negative reps, RPE out of bounds, TIME with reps rejected
        assertThatThrownBy(() ->
                        WorkoutSetRecord.create(
                                sessionId,
                                peId,
                                exId,
                                ExerciseModality.EXTERNAL_WEIGHT,
                                1,
                                -1,
                                new BigDecimal("20"),
                                LoadMode.TOTAL,
                                null,
                                null,
                                false,
                                false,
                                null,
                                null,
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        WorkoutSetRecord.create(
                                sessionId,
                                peId,
                                exId,
                                ExerciseModality.EXTERNAL_WEIGHT,
                                1,
                                10,
                                new BigDecimal("-5"),
                                LoadMode.TOTAL,
                                null,
                                null,
                                false,
                                false,
                                null,
                                null,
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        WorkoutSetRecord.create(
                                sessionId,
                                peId,
                                exId,
                                ExerciseModality.EXTERNAL_WEIGHT,
                                1,
                                10,
                                new BigDecimal("40"),
                                LoadMode.TOTAL,
                                null,
                                new BigDecimal("10.5"),
                                false,
                                false,
                                null,
                                null,
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        assertThatThrownBy(() ->
                        WorkoutSetRecord.create(
                                sessionId,
                                peId,
                                exId,
                                ExerciseModality.TIME,
                                1,
                                10,
                                null,
                                LoadMode.BODYWEIGHT_ONLY,
                                45,
                                null,
                                false,
                                false,
                                null,
                                null,
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Skipped set allowed without reps
        WorkoutSetRecord skipped =
                WorkoutSetRecord.create(
                        sessionId,
                        peId,
                        exId,
                        ExerciseModality.EXTERNAL_WEIGHT,
                        5,
                        null,
                        null,
                        LoadMode.TOTAL,
                        null,
                        null,
                        false,
                        true,
                        "Desconforto leve",
                        null,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        now);
        assertThat(skipped.skipped()).isTrue();

        // Session transitions
        WorkoutSession session =
                WorkoutSession.start(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        now,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        now);
        UUID closeKey = UUID.randomUUID();
        assertThat(session.complete(now.plusSeconds(1200), "Bom treino", closeKey, now)).isTrue();
        assertThat(session.complete(now.plusSeconds(1200), "Bom treino", closeKey, now)).isFalse();
        assertThatThrownBy(() -> session.complete(now, null, UUID.randomUUID(), now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
        assertThatThrownBy(session::ensureEditable)
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
        assertThatThrownBy(() -> session.cancel("tarde demais", UUID.randomUUID(), now))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    void serviceEnforcesIdempotencyBolaPostCloseCorrectionAndOutboxEvents() {
        Instant now = Instant.parse("2026-12-19T22:30:00Z");
        TimeProvider clock = () -> now;
        TransactionPort tx =
                new TransactionPort() {
                    @Override
                    public <T> T executeInTransaction(Supplier<T> action) {
                        return action.get();
                    }
                };

        UUID coachA = UUID.randomUUID();
        UUID coachB = UUID.randomUUID();
        UUID studentA = UUID.randomUUID();
        UUID studentB = UUID.randomUUID();

        Exercise bench =
                Exercise.create(
                        "Supino Reto",
                        "Peito",
                        ExerciseModality.EXTERNAL_WEIGHT,
                        ExerciseUnit.KG,
                        "Descer controlado",
                        null,
                        null,
                        null,
                        null,
                        false,
                        coachA,
                        now);
        PrescribedExercise prescribedBench =
                new PrescribedExercise(
                        UUID.randomUUID(), bench.id(), 1, 3, 8, 12, null, 90, null, null);
        PlanDay dayA = new PlanDay(UUID.randomUUID(), 1, "Dia A", null, List.of(prescribedBench));
        PlanVersion publishedV1 =
                new PlanVersion(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        1,
                        PlanVersionStatus.PUBLISHED,
                        "Plano Força",
                        null,
                        UUID.randomUUID(),
                        now,
                        coachA,
                        now,
                        now,
                        0L,
                        List.of(dayA));
        TrainingAssignment assignment =
                TrainingAssignment.create(
                        studentA,
                        coachA,
                        publishedV1.id(),
                        LocalDate.of(2026, 12, 1),
                        LocalDate.of(2026, 12, 31),
                        null,
                        UUID.randomUUID(),
                        now);

        InMemorySessionRepo sessionRepo = new InMemorySessionRepo();
        InMemorySetRepo setRepo = new InMemorySetRepo();
        InMemoryCorrectionRepo correctionRepo = new InMemoryCorrectionRepo();
        List<DomainEventEnvelope> publishedEvents = new ArrayList<>();
        OutboxPublisherPort outbox = publishedEvents::add;
        RecordAuditUseCase audit = cmd -> {};

        ExerciseRepository exRepo =
                new ExerciseRepository() {
                    @Override
                    public Optional<Exercise> findById(UUID id) {
                        return bench.id().equals(id) ? Optional.of(bench) : Optional.empty();
                    }

                    @Override
                    public Map<UUID, Exercise> findAllByIds(Collection<UUID> ids) {
                        return Map.of(bench.id(), bench);
                    }

                    @Override
                    public List<Exercise> findPage(
                            String muscleGroup,
                            ExerciseModality modality,
                            boolean includeArchived,
                            String searchQuery,
                            Instant cursorCreatedAt,
                            UUID cursorId,
                            int limitPlusOne) {
                        return List.of(bench);
                    }

                    @Override
                    public Exercise insert(Exercise exercise) {
                        return exercise;
                    }

                    @Override
                    public Exercise updateCheckingVersion(Exercise exercise, long expectedVersion) {
                        return exercise;
                    }
                };

        PlanVersionRepository versionRepo =
                new PlanVersionRepository() {
                    @Override
                    public Optional<PlanVersion> findById(UUID id) {
                        return publishedV1.id().equals(id)
                                ? Optional.of(publishedV1)
                                : Optional.empty();
                    }

                    @Override
                    public Map<UUID, PlanVersion> findAllByIds(Collection<UUID> ids) {
                        return Map.of(publishedV1.id(), publishedV1);
                    }

                    @Override
                    public Optional<PlanVersion> findDraftByPlanId(UUID planId) {
                        return Optional.empty();
                    }

                    @Override
                    public Optional<PlanVersion> findByPlanIdAndPublishIdempotencyKey(
                            UUID planId, UUID idempotencyKey) {
                        return Optional.empty();
                    }

                    @Override
                    public int findMaxPublishedVersionNumber(UUID planId) {
                        return 1;
                    }

                    @Override
                    public List<PlanVersion> findPublishedSummariesByPlanIds(
                            Collection<UUID> planIds) {
                        return List.of(publishedV1);
                    }

                    @Override
                    public PlanVersion insert(PlanVersion version) {
                        return version;
                    }

                    @Override
                    public PlanVersion updateDraftCheckingVersion(
                            PlanVersion draft, long expectedVersion) {
                        return draft;
                    }
                };

        TrainingAssignmentRepository assignRepo =
                new TrainingAssignmentRepository() {
                    @Override
                    public Optional<TrainingAssignment> findById(UUID id) {
                        return assignment.id().equals(id)
                                ? Optional.of(assignment)
                                : Optional.empty();
                    }

                    @Override
                    public Optional<TrainingAssignment> findByCoachAndIdempotencyKey(
                            UUID coachId, UUID idempotencyKey) {
                        return Optional.empty();
                    }

                    @Override
                    public List<TrainingAssignment> findActiveByStudentId(UUID studentId) {
                        return List.of(assignment);
                    }

                    @Override
                    public List<TrainingAssignment> findByStudentPage(
                            UUID studentId,
                            boolean activeOnly,
                            Instant cursorCreatedAt,
                            UUID cursorId,
                            int limitPlusOne) {
                        return List.of(assignment);
                    }

                    @Override
                    public TrainingAssignment insert(TrainingAssignment a) {
                        return a;
                    }

                    @Override
                    public TrainingAssignment update(TrainingAssignment a) {
                        return a;
                    }

                    @Override
                    public TrainingAssignment updateCheckingVersion(
                            TrainingAssignment a, long expectedVersion) {
                        return a;
                    }
                };

        StudentAccessPort studentAccess =
                new StudentAccessPort() {
                    @Override
                    public boolean isActiveStudent(UUID accountId) {
                        return studentA.equals(accountId);
                    }

                    @Override
                    public boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant t) {
                        return coachA.equals(coachId) && studentA.equals(studentId);
                    }
                };

        WorkoutSessionService service =
                new WorkoutSessionService(
                        sessionRepo,
                        setRepo,
                        correctionRepo,
                        assignRepo,
                        versionRepo,
                        exRepo,
                        studentAccess,
                        outbox,
                        audit,
                        tx,
                        clock);

        // Student B cannot start session on Student A's assignment
        assertThatThrownBy(() ->
                        service.startSession(
                                new WorkoutSessionUseCase.StartSessionCommand(
                                        studentB,
                                        assignment.id(),
                                        dayA.id(),
                                        UUID.randomUUID(),
                                        now,
                                        null,
                                        UUID.randomUUID(),
                                        "t-1")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Out-of-validity date rejected
        assertThatThrownBy(() ->
                        service.startSession(
                                new WorkoutSessionUseCase.StartSessionCommand(
                                        studentA,
                                        assignment.id(),
                                        dayA.id(),
                                        UUID.randomUUID(),
                                        Instant.parse("2027-02-01T10:00:00Z"),
                                        null,
                                        UUID.randomUUID(),
                                        "t-2")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Start session idempotent by clientId & idempotencyKey
        UUID sessionClientId = UUID.randomUUID();
        UUID startKey = UUID.randomUUID();
        WorkoutSessionUseCase.SessionDetailView started =
                service.startSession(
                        new WorkoutSessionUseCase.StartSessionCommand(
                                studentA,
                                assignment.id(),
                                dayA.id(),
                                sessionClientId,
                                now,
                                "Sessão 1",
                                startKey,
                                "t-3"));
        WorkoutSessionUseCase.SessionDetailView replayByClient =
                service.startSession(
                        new WorkoutSessionUseCase.StartSessionCommand(
                                studentA,
                                assignment.id(),
                                dayA.id(),
                                sessionClientId,
                                now,
                                "Sessão 1",
                                UUID.randomUUID(),
                                "t-4"));
        assertThat(replayByClient.session().id()).isEqualTo(started.session().id());

        // Student B cannot read Student A's session
        assertThatThrownBy(() -> service.getMySession(studentB, started.session().id()))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Record set + replay + update stale + update valid
        UUID setClientId = UUID.randomUUID();
        WorkoutSetRecord set1 =
                service.recordSet(
                        new WorkoutSessionUseCase.RecordSetCommand(
                                studentA,
                                started.session().id(),
                                prescribedBench.id(),
                                1,
                                10,
                                new BigDecimal("40.00"),
                                LoadMode.TOTAL,
                                null,
                                new BigDecimal("8.0"),
                                false,
                                false,
                                null,
                                null,
                                setClientId,
                                UUID.randomUUID(),
                                "t-5"));
        WorkoutSetRecord set1Replay =
                service.recordSet(
                        new WorkoutSessionUseCase.RecordSetCommand(
                                studentA,
                                started.session().id(),
                                prescribedBench.id(),
                                1,
                                10,
                                new BigDecimal("40.00"),
                                LoadMode.TOTAL,
                                null,
                                new BigDecimal("8.0"),
                                false,
                                false,
                                null,
                                null,
                                setClientId,
                                UUID.randomUUID(),
                                "t-6"));
        assertThat(set1Replay.id()).isEqualTo(set1.id());

        assertThatThrownBy(() ->
                        service.updateSet(
                                new WorkoutSessionUseCase.UpdateSetCommand(
                                        studentA,
                                        started.session().id(),
                                        set1.id(),
                                        12,
                                        false,
                                        null,
                                        false,
                                        null,
                                        null,
                                        false,
                                        null,
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        99L,
                                        "t-7")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.STALE_VERSION);

        WorkoutSetRecord updatedSet =
                service.updateSet(
                        new WorkoutSessionUseCase.UpdateSetCommand(
                                studentA,
                                started.session().id(),
                                set1.id(),
                                11,
                                false,
                                new BigDecimal("42.50"),
                                false,
                                null,
                                null,
                                false,
                                null,
                                false,
                                null,
                                null,
                                null,
                                "Ajuste",
                                0L,
                                "t-8"));
        assertThat(updatedSet.reps()).isEqualTo(11);
        assertThat(updatedSet.version()).isEqualTo(1L);

        // Complete emits exactly 1 WorkoutCompleted.v1 even on replay
        UUID completeKey = UUID.randomUUID();
        WorkoutSessionUseCase.SessionDetailView completed =
                service.completeSession(
                        new WorkoutSessionUseCase.CompleteSessionCommand(
                                studentA,
                                started.session().id(),
                                now.plusSeconds(1800),
                                "Concluído",
                                completeKey,
                                "t-9"));
        service.completeSession(
                new WorkoutSessionUseCase.CompleteSessionCommand(
                        studentA,
                        started.session().id(),
                        now.plusSeconds(1800),
                        "Concluído",
                        completeKey,
                        "t-10"));
        assertThat(completed.session().status()).isEqualTo(WorkoutSessionStatus.COMPLETED);
        assertThat(publishedEvents).hasSize(1);
        assertThat(publishedEvents.getFirst().type()).isEqualTo("WorkoutCompleted.v1");

        // Direct set edit blocked on COMPLETED session -> must use correction
        assertThatThrownBy(() ->
                        service.updateSet(
                                new WorkoutSessionUseCase.UpdateSetCommand(
                                        studentA,
                                        started.session().id(),
                                        set1.id(),
                                        12,
                                        false,
                                        null,
                                        false,
                                        null,
                                        null,
                                        false,
                                        null,
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        1L,
                                        "t-11")))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CONFLICT);

        // Audited correction creates revision 2 + emits WorkoutCorrected.v1
        UUID corrKey = UUID.randomUUID();
        WorkoutSessionUseCase.CorrectionResult corr =
                service.correctSession(
                        new WorkoutSessionUseCase.CorrectSessionCommand(
                                studentA,
                                started.session().id(),
                                "Corrigir carga digitada",
                                List.of(
                                        new WorkoutSessionUseCase.SetCorrectionItem(
                                                set1.id(),
                                                null,
                                                false,
                                                new BigDecimal("45.00"),
                                                false,
                                                null,
                                                null,
                                                false,
                                                null,
                                                false,
                                                null,
                                                null,
                                                null,
                                                null,
                                                false)),
                                completed.session().version(),
                                corrKey,
                                "t-12"));
        assertThat(corr.session().revision()).isEqualTo(2);
        assertThat(corr.correction().revision()).isEqualTo(2);
        assertThat(publishedEvents).hasSize(2);
        assertThat(publishedEvents.get(1).type()).isEqualTo("WorkoutCorrected.v1");

        // Canceled session emits NO WorkoutCompleted.v1 and is excluded by default from coach query
        WorkoutSessionUseCase.SessionDetailView session2 =
                service.startSession(
                        new WorkoutSessionUseCase.StartSessionCommand(
                                studentA,
                                assignment.id(),
                                dayA.id(),
                                UUID.randomUUID(),
                                now.plusSeconds(3600),
                                null,
                                UUID.randomUUID(),
                                "t-13"));
        service.cancelSession(
                new WorkoutSessionUseCase.CancelSessionCommand(
                        studentA,
                        session2.session().id(),
                        "Imprevisto",
                        UUID.randomUUID(),
                        "t-14"));
        assertThat(publishedEvents).hasSize(2);

        // Unlinked coach B receives 403; linked coach A sees only non-canceled by default
        assertThatThrownBy(() ->
                        service.listStudentSessionsForCoach(
                                new WorkoutSessionUseCase.ListStudentSessionsForCoachQuery(
                                        coachB,
                                        Set.of("COACH"),
                                        false,
                                        studentA,
                                        null,
                                        null,
                                        null,
                                        false,
                                        null,
                                        10)))
                .isInstanceOf(TrainingException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        WorkoutSessionUseCase.SessionPageResult coachPage =
                service.listStudentSessionsForCoach(
                        new WorkoutSessionUseCase.ListStudentSessionsForCoachQuery(
                                coachA,
                                Set.of("COACH"),
                                false,
                                studentA,
                                null,
                                null,
                                null,
                                false,
                                null,
                                10));
        assertThat(coachPage.items()).hasSize(1);
        assertThat(coachPage.items().getFirst().session().status())
                .isEqualTo(WorkoutSessionStatus.COMPLETED);
    }

    private static final class InMemorySessionRepo implements WorkoutSessionRepository {
        private final Map<UUID, WorkoutSession> store = new HashMap<>();

        @Override
        public Optional<WorkoutSession> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<WorkoutSession> findByIdForUpdate(UUID id) {
            return findById(id);
        }

        @Override
        public Optional<WorkoutSession> findByStudentAndClientId(UUID studentId, UUID clientId) {
            return store.values().stream()
                    .filter(s -> s.studentId().equals(studentId) && s.clientId().equals(clientId))
                    .findFirst();
        }

        @Override
        public Optional<WorkoutSession> findByStudentAndStartIdempotencyKey(
                UUID studentId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(s ->
                            s.studentId().equals(studentId)
                                    && idempotencyKey.equals(s.startIdempotencyKey()))
                    .findFirst();
        }

        @Override
        public List<WorkoutSession> findPage(
                UUID studentId,
                WorkoutSessionStatus status,
                boolean excludeCanceled,
                Instant from,
                Instant to,
                UUID exerciseId,
                Instant cursorStartedAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(s -> s.studentId().equals(studentId))
                    .filter(s -> status == null || s.status() == status)
                    .filter(s -> !excludeCanceled || s.status() != WorkoutSessionStatus.CANCELED)
                    .sorted(
                            Comparator.comparing(WorkoutSession::startedAt)
                                    .reversed()
                                    .thenComparing(WorkoutSession::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public WorkoutSession insert(WorkoutSession session) {
            store.put(session.id(), session);
            return session;
        }

        @Override
        public WorkoutSession update(WorkoutSession session) {
            session.setVersion(session.version() + 1);
            store.put(session.id(), session);
            return session;
        }
    }

    private static final class InMemorySetRepo implements WorkoutSetRepository {
        private final Map<UUID, WorkoutSetRecord> store = new HashMap<>();

        @Override
        public Optional<WorkoutSetRecord> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Optional<WorkoutSetRecord> findBySessionAndClientId(UUID sessionId, UUID clientId) {
            return store.values().stream()
                    .filter(s -> s.sessionId().equals(sessionId) && s.clientId().equals(clientId))
                    .findFirst();
        }

        @Override
        public Optional<WorkoutSetRecord> findBySessionAndIdempotencyKey(
                UUID sessionId, UUID idempotencyKey) {
            return store.values().stream()
                    .filter(s ->
                            s.sessionId().equals(sessionId)
                                    && idempotencyKey.equals(s.idempotencyKey()))
                    .findFirst();
        }

        @Override
        public boolean existsActiveOrdinal(UUID sessionId, UUID prescribedExerciseId, int ordinal) {
            return store.values().stream()
                    .anyMatch(s ->
                            s.sessionId().equals(sessionId)
                                    && s.prescribedExerciseId().equals(prescribedExerciseId)
                                    && s.ordinal() == ordinal
                                    && !s.isDeleted());
        }

        @Override
        public List<WorkoutSetRecord> findActiveBySessionId(UUID sessionId) {
            return store.values().stream()
                    .filter(s -> s.sessionId().equals(sessionId) && !s.isDeleted())
                    .sorted(Comparator.comparingInt(WorkoutSetRecord::ordinal))
                    .toList();
        }

        @Override
        public Map<UUID, List<WorkoutSetRecord>> findActiveBySessionIds(
                Collection<UUID> sessionIds) {
            Map<UUID, List<WorkoutSetRecord>> map = new HashMap<>();
            for (UUID sid : sessionIds) {
                map.put(sid, findActiveBySessionId(sid));
            }
            return map;
        }

        @Override
        public WorkoutSetRecord insert(WorkoutSetRecord set) {
            store.put(set.id(), set);
            return set;
        }

        @Override
        public WorkoutSetRecord updateCheckingVersion(WorkoutSetRecord set, long expectedVersion) {
            if (set.version() != expectedVersion) {
                throw new TrainingException(ErrorCode.STALE_VERSION, "stale");
            }
            set.setVersion(expectedVersion + 1);
            store.put(set.id(), set);
            return set;
        }

        @Override
        public WorkoutSetRecord update(WorkoutSetRecord set) {
            set.setVersion(set.version() + 1);
            store.put(set.id(), set);
            return set;
        }
    }

    private static final class InMemoryCorrectionRepo implements WorkoutCorrectionRepository {
        private final List<WorkoutCorrection> store = new ArrayList<>();

        @Override
        public List<WorkoutCorrection> findBySessionId(UUID sessionId) {
            return store.stream().filter(c -> c.sessionId().equals(sessionId)).toList();
        }

        @Override
        public Optional<WorkoutCorrection> findBySessionAndIdempotencyKey(
                UUID sessionId, UUID idempotencyKey) {
            return store.stream()
                    .filter(c ->
                            c.sessionId().equals(sessionId)
                                    && c.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public WorkoutCorrection insert(WorkoutCorrection correction) {
            store.add(correction);
            return correction;
        }
    }
}
