package io.github.jvpgjava.teamgrando.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.health.application.HealthFeatureSettings;
import io.github.jvpgjava.teamgrando.health.application.port.in.HealthUseCase;
import io.github.jvpgjava.teamgrando.health.application.port.out.BodyMeasurementRepository;
import io.github.jvpgjava.teamgrando.health.application.port.out.GoalReflectionRepository;
import io.github.jvpgjava.teamgrando.health.application.port.out.HealthAccessPort;
import io.github.jvpgjava.teamgrando.health.application.port.out.PrivateHealthGoalRepository;
import io.github.jvpgjava.teamgrando.health.application.usecase.HealthService;
import io.github.jvpgjava.teamgrando.health.domain.exception.HealthException;
import io.github.jvpgjava.teamgrando.health.domain.model.BodyMeasurement;
import io.github.jvpgjava.teamgrando.health.domain.model.GoalReflection;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalKind;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalStatus;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthShareableField;
import io.github.jvpgjava.teamgrando.health.domain.model.MeasurementSource;
import io.github.jvpgjava.teamgrando.health.domain.model.PrivateHealthGoal;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HealthDomainAndApplicationTest {

    private InMemoryMeasurementRepo measurementRepo;
    private InMemoryGoalRepo goalRepo;
    private InMemoryReflectionRepo reflectionRepo;
    private InMemoryAccessPort accessPort;
    private List<DomainEventEnvelope> outbox;
    private List<RecordAuditUseCase.RecordAuditCommand> audits;
    private MutableClock clock;

    private UUID studentA;
    private UUID studentB;
    private UUID coachA;
    private UUID coachB;
    private UUID nutritionist;

    @BeforeEach
    void setUp() {
        measurementRepo = new InMemoryMeasurementRepo();
        goalRepo = new InMemoryGoalRepo();
        reflectionRepo = new InMemoryReflectionRepo();
        accessPort = new InMemoryAccessPort();
        outbox = new ArrayList<>();
        audits = new ArrayList<>();
        clock = new MutableClock(Instant.parse("2026-12-20T12:00:00Z"));

        studentA = UUID.randomUUID();
        studentB = UUID.randomUUID();
        coachA = UUID.randomUUID();
        coachB = UUID.randomUUID();
        nutritionist = UUID.randomUUID();
        accessPort.addStudent(studentA, "America/Sao_Paulo");
        accessPort.addStudent(studentB, "UTC");
        accessPort.linkCoach(coachA, studentA);
    }

    private HealthService createService(boolean sharingEnabled) {
        return new HealthService(
                measurementRepo,
                goalRepo,
                reflectionRepo,
                accessPort,
                outbox::add,
                audits::add,
                Supplier::get,
                clock,
                new HealthFeatureSettings(sharingEnabled));
    }

    @Test
    void domainPlausibilityOptionalFieldsCsvAndGoalReflectionValidations() {
        Instant now = clock.now();

        // CSV roundtrip
        assertThat(HealthShareableField.toCsv(Set.of())).isNull();
        assertThat(HealthShareableField.fromCsv(null)).isEmpty();
        assertThat(HealthShareableField.fromCsv(" ")).isEmpty();
        String csv =
                HealthShareableField.toCsv(
                        Set.of(HealthShareableField.WEIGHT_KG, HealthShareableField.WAIST_CM));
        assertThat(HealthShareableField.fromCsv(csv))
                .containsExactlyInAnyOrder(
                        HealthShareableField.WEIGHT_KG, HealthShareableField.WAIST_CM);

        // All numeric fields optional (student can submit none!)
        BodyMeasurement empty =
                BodyMeasurement.create(
                        studentA,
                        now,
                        "America/Sao_Paulo",
                        null,
                        null,
                        null,
                        null,
                        null,
                        "AUTO_RELATO",
                        MeasurementSource.MANUAL,
                        null,
                        "Me senti bem disposto hoje",
                        now);
        assertThat(empty.weightKg()).isNull();
        assertThat(empty.sharedFields()).isEmpty();

        // Physical plausibility bounds (no clinical judgment)
        assertThatThrownBy(() ->
                        BodyMeasurement.create(
                                studentA,
                                now,
                                "UTC",
                                new BigDecimal("0"),
                                null,
                                null,
                                null,
                                null,
                                null,
                                MeasurementSource.MANUAL,
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);
        assertThatThrownBy(() ->
                        BodyMeasurement.create(
                                studentA,
                                now,
                                "UTC",
                                new BigDecimal("501"),
                                null,
                                null,
                                null,
                                null,
                                null,
                                MeasurementSource.MANUAL,
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class);
        assertThatThrownBy(() ->
                        BodyMeasurement.create(
                                studentA,
                                now,
                                "UTC",
                                null,
                                new BigDecimal("35"),
                                null,
                                null,
                                null,
                                null,
                                MeasurementSource.MANUAL,
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class);
        assertThatThrownBy(() ->
                        BodyMeasurement.create(
                                studentA,
                                now,
                                "UTC",
                                null,
                                null,
                                new BigDecimal("80"),
                                null,
                                null,
                                null,
                                MeasurementSource.MANUAL,
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class);
        assertThatThrownBy(() ->
                        BodyMeasurement.create(
                                studentA,
                                now,
                                "UTC",
                                null,
                                null,
                                null,
                                new BigDecimal("350"),
                                null,
                                null,
                                MeasurementSource.MANUAL,
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class);
        assertThatThrownBy(() ->
                        BodyMeasurement.create(
                                studentA,
                                now,
                                "UTC",
                                null,
                                null,
                                null,
                                null,
                                new BigDecimal("10"),
                                null,
                                MeasurementSource.MANUAL,
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class);
        assertThatThrownBy(() ->
                        BodyMeasurement.create(
                                studentA,
                                now,
                                "Invalid/Zone",
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                MeasurementSource.MANUAL,
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class);

        // PrivateHealthGoal validations
        assertThatThrownBy(() ->
                        PrivateHealthGoal.create(
                                studentA,
                                HealthGoalKind.CUSTOM,
                                " ",
                                null,
                                null,
                                LocalDate.of(2026, 12, 1),
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class);
        assertThatThrownBy(() ->
                        PrivateHealthGoal.create(
                                studentA,
                                HealthGoalKind.WEIGHT_KG,
                                "Meta",
                                new BigDecimal("-1"),
                                "kg",
                                LocalDate.of(2026, 12, 1),
                                null,
                                null,
                                now))
                .isInstanceOf(HealthException.class);
        assertThatThrownBy(() ->
                        PrivateHealthGoal.create(
                                studentA,
                                HealthGoalKind.WEIGHT_KG,
                                "Meta",
                                new BigDecimal("70"),
                                "kg",
                                LocalDate.of(2026, 12, 10),
                                LocalDate.of(2026, 12, 5),
                                null,
                                now))
                .isInstanceOf(HealthException.class);

        // GoalReflection validations
        assertThatThrownBy(() ->
                        GoalReflection.create(
                                UUID.randomUUID(),
                                studentA,
                                LocalDate.of(2026, 12, 20),
                                " ",
                                null,
                                false,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(HealthException.class);
        assertThatThrownBy(() ->
                        GoalReflection.create(
                                UUID.randomUUID(),
                                studentA,
                                LocalDate.of(2026, 12, 20),
                                "ok",
                                "x".repeat(33),
                                false,
                                UUID.randomUUID(),
                                now))
                .isInstanceOf(HealthException.class);
    }

    @Test
    void measurementsGoalsReflectionsAndGranularSharedSummaryWithRevocation() {
        HealthService service = createService(true);

        // 1. Measurements CRUD, partial/null fields, optimistic locking, BOLA, pagination & delete
        BodyMeasurement m1 =
                service.createMeasurement(
                        new HealthUseCase.CreateMeasurementCommand(
                                studentA,
                                Instant.parse("2026-12-10T10:00:00Z"),
                                "America/Sao_Paulo",
                                new BigDecimal("78.50"),
                                new BigDecimal("176.00"),
                                new BigDecimal("18.20"),
                                new BigDecimal("64.20"),
                                new BigDecimal("82.00"),
                                "BIOIMPEDANCE",
                                MeasurementSource.MANUAL,
                                Set.of(HealthShareableField.WEIGHT_KG),
                                "Nota estritamente privada",
                                "t-m1"));
        BodyMeasurement m2 =
                service.createMeasurement(
                        new HealthUseCase.CreateMeasurementCommand(
                                studentA,
                                Instant.parse("2026-12-20T10:00:00Z"),
                                null,
                                new BigDecimal("77.90"),
                                null,
                                null,
                                null,
                                null,
                                "SCALE_HOME",
                                MeasurementSource.MANUAL,
                                Set.of(),
                                null,
                                "t-m2"));

        HealthUseCase.MeasurementPageResult page1 =
                service.listMyMeasurements(
                        new HealthUseCase.ListMeasurementsQuery(studentA, null, null, null, 1));
        assertThat(page1.hasMore()).isTrue();
        assertThat(
                        service.listMyMeasurements(
                                        new HealthUseCase.ListMeasurementsQuery(
                                                studentA, null, null, page1.nextCursor(), 0))
                                .items())
                .hasSize(1);
        assertThatThrownBy(() ->
                        service.listMyMeasurements(
                                new HealthUseCase.ListMeasurementsQuery(
                                        studentA, null, null, "bad!", 10)))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);

        // BOLA & stale version on update/delete
        assertThatThrownBy(() ->
                        service.updateMeasurement(
                                new HealthUseCase.UpdateMeasurementCommand(
                                        studentB,
                                        m1.id(),
                                        null,
                                        new BigDecimal("70"),
                                        false,
                                        null,
                                        false,
                                        null,
                                        false,
                                        null,
                                        false,
                                        null,
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        false,
                                        0L,
                                        "t")))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.updateMeasurement(
                                new HealthUseCase.UpdateMeasurementCommand(
                                        studentA,
                                        m1.id(),
                                        null,
                                        new BigDecimal("70"),
                                        false,
                                        null,
                                        false,
                                        null,
                                        false,
                                        null,
                                        false,
                                        null,
                                        false,
                                        null,
                                        null,
                                        null,
                                        null,
                                        false,
                                        5L,
                                        "t")))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.STALE_VERSION);

        BodyMeasurement updatedM2 =
                service.updateMeasurement(
                        new HealthUseCase.UpdateMeasurementCommand(
                                studentA,
                                m2.id(),
                                null,
                                new BigDecimal("77.50"),
                                false,
                                null,
                                true,
                                null,
                                true,
                                null,
                                true,
                                null,
                                true,
                                "SCALE_HOME",
                                MeasurementSource.DEVICE_SYNC,
                                Set.of(HealthShareableField.WEIGHT_KG),
                                null,
                                true,
                                0L,
                                "t-u2"));
        assertThat(updatedM2.weightKg()).isEqualByComparingTo("77.50");

        // 2. Private goals (completing goal emits ZERO game rewards!)
        PrivateHealthGoal goal =
                service.createGoal(
                        new HealthUseCase.CreateGoalCommand(
                                studentA,
                                HealthGoalKind.WEIGHT_KG,
                                "Manter rotina sustentável",
                                new BigDecimal("75.00"),
                                "kg",
                                LocalDate.of(2026, 12, 1),
                                LocalDate.of(2027, 3, 1),
                                "Sem pressa",
                                "t-g1"));
        assertThat(service.listMyGoals(studentA)).hasSize(1);
        assertThat(service.listMyGoals(studentA).getFirst().latestMeasuredValue())
                .isEqualByComparingTo("77.50");

        PrivateHealthGoal completedGoal =
                service.updateGoal(
                        new HealthUseCase.UpdateGoalCommand(
                                studentA,
                                goal.id(),
                                "Rotina consolidada",
                                null,
                                false,
                                "kg",
                                HealthGoalStatus.COMPLETED,
                                null,
                                true,
                                null,
                                true,
                                0L,
                                "t-gu1"));
        assertThat(completedGoal.status()).isEqualTo(HealthGoalStatus.COMPLETED);
        assertThat(outbox).isEmpty();

        // 3. Reflections: opt-in neutral credit emits minimal ReflectionRecorded.v1; opt-out emits
        // nothing
        UUID refIdem1 = UUID.randomUUID();
        GoalReflection r1 =
                service.recordGoalReflection(
                        new HealthUseCase.RecordGoalReflectionCommand(
                                studentA,
                                goal.id(),
                                LocalDate.of(2026, 12, 20),
                                "Dormi melhor esta semana",
                                "CALM",
                                true,
                                refIdem1,
                                "t-ref1"));
        assertThat(outbox).hasSize(1);
        assertThat(outbox.getFirst().type()).isEqualTo("ReflectionRecorded.v1");
        assertThat(outbox.getFirst().payload())
                .containsOnlyKeys("studentId", "logId", "occurredAt");
        // Idempotent replay
        assertThat(
                        service.recordGoalReflection(
                                        new HealthUseCase.RecordGoalReflectionCommand(
                                                studentA,
                                                goal.id(),
                                                LocalDate.of(2026, 12, 20),
                                                "Dormi melhor esta semana",
                                                "CALM",
                                                true,
                                                refIdem1,
                                                "t-ref1"))
                                .id())
                .isEqualTo(r1.id());
        // Opt-out reflection emits nothing
        service.recordGoalReflection(
                new HealthUseCase.RecordGoalReflectionCommand(
                        studentA,
                        goal.id(),
                        LocalDate.of(2026, 12, 20),
                        "Sem pedido de crédito",
                        null,
                        false,
                        UUID.randomUUID(),
                        "t-ref2"));
        assertThat(outbox).hasSize(1);

        // 4. Shared Health Summary ACL: gate OFF, unlinked coach, missing consent, granular fields,
        // revocation
        HealthUseCase.Actor coachAActor = new HealthUseCase.Actor(coachA, Set.of("COACH"), false);
        HealthUseCase.Actor coachBActor = new HealthUseCase.Actor(coachB, Set.of("COACH"), false);
        HealthUseCase.Actor nutriActor =
                new HealthUseCase.Actor(nutritionist, Set.of("NUTRITIONIST"), false);
        HealthUseCase.Actor studentActor =
                new HealthUseCase.Actor(studentB, Set.of("STUDENT"), false);

        HealthService gateOff = createService(false);
        assertThatThrownBy(() ->
                        gateOff.getSharedHealthSummary(
                                new HealthUseCase.SharedHealthSummaryQuery(
                                        coachAActor, studentA, null, null, "t")))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);

        assertThatThrownBy(() ->
                        service.getSharedHealthSummary(
                                new HealthUseCase.SharedHealthSummaryQuery(
                                        studentActor, studentA, null, null, "t")))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.getSharedHealthSummary(
                                new HealthUseCase.SharedHealthSummaryQuery(
                                        coachBActor, studentA, null, null, "t")))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatThrownBy(() ->
                        service.getSharedHealthSummary(
                                new HealthUseCase.SharedHealthSummaryQuery(
                                        coachAActor, studentA, null, null, "t")))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);

        // Grant consent -> Coach A and Nutritionist see ONLY WEIGHT_KG (NOT bodyFatPct, waistCm,
        // leanMassKg, heightCm!)
        accessPort.setHealthConsent(studentA, true);
        HealthUseCase.SharedHealthSummaryView shared =
                service.getSharedHealthSummary(
                        new HealthUseCase.SharedHealthSummaryQuery(
                                coachAActor,
                                studentA,
                                LocalDate.of(2026, 12, 1),
                                LocalDate.of(2026, 12, 31),
                                "t-sh1"));
        assertThat(shared.sampleCount()).isEqualTo(2);
        assertThat(shared.authorizedFieldsPresent())
                .containsExactly(HealthShareableField.WEIGHT_KG);
        assertThat(shared.points().getFirst().weightKg()).isEqualByComparingTo("78.50");
        assertThat(shared.points().getFirst().bodyFatPct()).isNull();
        assertThat(shared.points().getFirst().waistCm()).isNull();
        assertThat(audits).anyMatch(a -> a.action().equals("HEALTH_SHARED_SUMMARY_VIEWED"));

        // Nutritionist also authorized
        assertThat(
                        service.getSharedHealthSummary(
                                        new HealthUseCase.SharedHealthSummaryQuery(
                                                nutriActor, studentA, null, null, "t-sh2"))
                                .sampleCount())
                .isEqualTo(2);

        // Deleting m2 removes it immediately from shared summary
        service.deleteMeasurement(
                new HealthUseCase.DeleteMeasurementCommand(studentA, m2.id(), 1L, "t-del"));
        assertThat(
                        service.getSharedHealthSummary(
                                        new HealthUseCase.SharedHealthSummaryQuery(
                                                coachAActor, studentA, null, null, "t-sh3"))
                                .sampleCount())
                .isEqualTo(1);

        // Revoking consent immediately blocks access (403)
        accessPort.setHealthConsent(studentA, false);
        assertThatThrownBy(() ->
                        service.getSharedHealthSummary(
                                new HealthUseCase.SharedHealthSummaryQuery(
                                        coachAActor, studentA, null, null, "t-sh4")))
                .isInstanceOf(HealthException.class)
                .extracting(e -> ((HealthException) e).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    private static final class MutableClock implements TimeProvider {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        @Override
        public Instant now() {
            return current;
        }
    }

    private static final class InMemoryMeasurementRepo implements BodyMeasurementRepository {
        private final Map<UUID, BodyMeasurement> store = new HashMap<>();

        @Override
        public Optional<BodyMeasurement> findActiveById(UUID id) {
            return Optional.ofNullable(store.get(id)).filter(m -> m.deletedAt() == null);
        }

        @Override
        public List<BodyMeasurement> findActiveByStudentPage(
                UUID studentId,
                LocalDate fromDate,
                LocalDate toDate,
                Instant cursorTakenAt,
                UUID cursorId,
                int limitPlusOne) {
            return store.values().stream()
                    .filter(m -> m.deletedAt() == null && m.studentId().equals(studentId))
                    .filter(m -> fromDate == null || !m.localDate().isBefore(fromDate))
                    .filter(m -> toDate == null || !m.localDate().isAfter(toDate))
                    .filter(m ->
                            cursorTakenAt == null
                                    || m.takenAt().isBefore(cursorTakenAt)
                                    || (m.takenAt().equals(cursorTakenAt)
                                            && m.id().compareTo(cursorId) < 0))
                    .sorted(
                            Comparator.comparing(BodyMeasurement::takenAt)
                                    .reversed()
                                    .thenComparing(BodyMeasurement::id, Comparator.reverseOrder()))
                    .limit(limitPlusOne)
                    .toList();
        }

        @Override
        public List<BodyMeasurement> findActiveByStudentDateRange(
                UUID studentId, LocalDate fromDate, LocalDate toDate) {
            return store.values().stream()
                    .filter(m -> m.deletedAt() == null && m.studentId().equals(studentId))
                    .filter(m -> fromDate == null || !m.localDate().isBefore(fromDate))
                    .filter(m -> toDate == null || !m.localDate().isAfter(toDate))
                    .sorted(
                            Comparator.comparing(BodyMeasurement::takenAt)
                                    .thenComparing(BodyMeasurement::id))
                    .toList();
        }

        @Override
        public Optional<BodyMeasurement> findLatestActiveByStudent(UUID studentId) {
            return store.values().stream()
                    .filter(m -> m.deletedAt() == null && m.studentId().equals(studentId))
                    .max(Comparator.comparing(BodyMeasurement::takenAt));
        }

        @Override
        public BodyMeasurement insert(BodyMeasurement m) {
            store.put(m.id(), m);
            return m;
        }

        @Override
        public BodyMeasurement updateCheckingVersion(BodyMeasurement m, long expectedVersion) {
            m.setVersion(expectedVersion + 1);
            store.put(m.id(), m);
            return m;
        }
    }

    private static final class InMemoryGoalRepo implements PrivateHealthGoalRepository {
        private final Map<UUID, PrivateHealthGoal> store = new HashMap<>();

        @Override
        public Optional<PrivateHealthGoal> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<PrivateHealthGoal> findByStudentId(UUID studentId) {
            return store.values().stream()
                    .filter(g -> g.studentId().equals(studentId))
                    .sorted(Comparator.comparing(PrivateHealthGoal::createdAt).reversed())
                    .toList();
        }

        @Override
        public PrivateHealthGoal insert(PrivateHealthGoal goal) {
            store.put(goal.id(), goal);
            return goal;
        }

        @Override
        public PrivateHealthGoal updateCheckingVersion(
                PrivateHealthGoal goal, long expectedVersion) {
            goal.setVersion(expectedVersion + 1);
            store.put(goal.id(), goal);
            return goal;
        }
    }

    private static final class InMemoryReflectionRepo implements GoalReflectionRepository {
        private final List<GoalReflection> list = new ArrayList<>();

        @Override
        public Optional<GoalReflection> findByGoalAndIdempotencyKey(
                UUID goalId, UUID idempotencyKey) {
            return list.stream()
                    .filter(r ->
                            r.goalId().equals(goalId) && r.idempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public Map<UUID, ReflectionStats> summarizeByStudent(UUID studentId) {
            Map<UUID, List<GoalReflection>> grouped = new HashMap<>();
            for (GoalReflection r : list) {
                if (r.studentId().equals(studentId)) {
                    grouped.computeIfAbsent(r.goalId(), k -> new ArrayList<>()).add(r);
                }
            }
            Map<UUID, ReflectionStats> out = new HashMap<>();
            grouped.forEach((goalId, items) -> {
                LocalDate maxDate =
                        items.stream()
                                .map(GoalReflection::reflectionDate)
                                .max(LocalDate::compareTo)
                                .orElse(null);
                out.put(goalId, new ReflectionStats(items.size(), maxDate));
            });
            return out;
        }

        @Override
        public GoalReflection insert(GoalReflection reflection) {
            list.add(reflection);
            return reflection;
        }
    }

    private static final class InMemoryAccessPort implements HealthAccessPort {
        private final Map<UUID, String> students = new HashMap<>();
        private final Set<UUID> consented = new HashSet<>();
        private final Set<String> coachLinks = new HashSet<>();

        void addStudent(UUID id, String tz) {
            students.put(id, tz);
        }

        void setHealthConsent(UUID id, boolean granted) {
            if (granted) {
                consented.add(id);
            } else {
                consented.remove(id);
            }
        }

        void linkCoach(UUID coachId, UUID studentId) {
            coachLinks.add(coachId + ":" + studentId);
        }

        @Override
        public boolean hasActiveHealthDataSharingConsent(UUID studentId) {
            return consented.contains(studentId);
        }

        @Override
        public boolean hasActiveCoachLink(UUID coachId, UUID studentId, Instant now) {
            return coachLinks.contains(coachId + ":" + studentId);
        }

        @Override
        public boolean studentExists(UUID studentId) {
            return students.containsKey(studentId);
        }

        @Override
        public Optional<String> findAccountTimezone(UUID accountId) {
            return Optional.ofNullable(students.get(accountId));
        }
    }
}
