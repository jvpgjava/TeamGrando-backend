package io.github.jvpgjava.teamgrando.health.application.usecase;

import io.github.jvpgjava.teamgrando.audit.application.port.in.RecordAuditUseCase;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.event.DomainEventEnvelope;
import io.github.jvpgjava.teamgrando.common.event.OutboxPublisherPort;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.health.application.HealthFeatureSettings;
import io.github.jvpgjava.teamgrando.health.application.port.in.HealthUseCase;
import io.github.jvpgjava.teamgrando.health.application.port.out.BodyMeasurementRepository;
import io.github.jvpgjava.teamgrando.health.application.port.out.GoalReflectionRepository;
import io.github.jvpgjava.teamgrando.health.application.port.out.HealthAccessPort;
import io.github.jvpgjava.teamgrando.health.application.port.out.PrivateHealthGoalRepository;
import io.github.jvpgjava.teamgrando.health.domain.exception.HealthException;
import io.github.jvpgjava.teamgrando.health.domain.model.BodyMeasurement;
import io.github.jvpgjava.teamgrando.health.domain.model.GoalReflection;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalKind;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthShareableField;
import io.github.jvpgjava.teamgrando.health.domain.model.PrivateHealthGoal;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class HealthService implements HealthUseCase {

    private static final String DEFAULT_TIMEZONE = "America/Sao_Paulo";

    private final BodyMeasurementRepository measurementRepository;
    private final PrivateHealthGoalRepository goalRepository;
    private final GoalReflectionRepository reflectionRepository;
    private final HealthAccessPort accessPort;
    private final OutboxPublisherPort outboxPublisher;
    private final RecordAuditUseCase auditUseCase;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;
    private final HealthFeatureSettings featureSettings;

    public HealthService(
            BodyMeasurementRepository measurementRepository,
            PrivateHealthGoalRepository goalRepository,
            GoalReflectionRepository reflectionRepository,
            HealthAccessPort accessPort,
            OutboxPublisherPort outboxPublisher,
            RecordAuditUseCase auditUseCase,
            TransactionPort transactionPort,
            TimeProvider timeProvider,
            HealthFeatureSettings featureSettings) {
        this.measurementRepository = measurementRepository;
        this.goalRepository = goalRepository;
        this.reflectionRepository = reflectionRepository;
        this.accessPort = accessPort;
        this.outboxPublisher = outboxPublisher;
        this.auditUseCase = auditUseCase;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
        this.featureSettings = featureSettings;
    }

    @Override
    public MeasurementPageResult listMyMeasurements(ListMeasurementsQuery query) {
        int limit = normalizeLimit(query.limit());
        DecodedCursor cursor = decodeCursor(query.cursor());
        List<BodyMeasurement> fetched =
                measurementRepository.findActiveByStudentPage(
                        query.studentId(),
                        query.fromDate(),
                        query.toDate(),
                        cursor != null ? cursor.ts() : null,
                        cursor != null ? cursor.id() : null,
                        limit + 1);
        boolean hasMore = fetched.size() > limit;
        List<BodyMeasurement> page = hasMore ? fetched.subList(0, limit) : fetched;
        String nextCursor =
                hasMore ? encodeCursor(page.getLast().takenAt(), page.getLast().id()) : null;
        return new MeasurementPageResult(List.copyOf(page), nextCursor, hasMore);
    }

    @Override
    public BodyMeasurement createMeasurement(CreateMeasurementCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            String timezone = resolveTimezone(command.timezone(), command.studentId());
            BodyMeasurement measurement =
                    BodyMeasurement.create(
                            command.studentId(),
                            command.takenAt(),
                            timezone,
                            command.weightKg(),
                            command.heightCm(),
                            command.bodyFatPct(),
                            command.leanMassKg(),
                            command.waistCm(),
                            command.method(),
                            command.source(),
                            command.sharedFields(),
                            command.note(),
                            now);
            return measurementRepository.insert(measurement);
        });
    }

    @Override
    public BodyMeasurement updateMeasurement(UpdateMeasurementCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            BodyMeasurement measurement =
                    measurementRepository
                            .findActiveById(command.measurementId())
                            .orElseThrow(() ->
                                    new HealthException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Registro de medida não encontrado."));
            if (!measurement.studentId().equals(command.studentId())) {
                throw new HealthException(
                        ErrorCode.FORBIDDEN,
                        "Você não possui permissão para editar este registro de medida.");
            }
            if (measurement.version() != command.expectedVersion()) {
                throw new HealthException(
                        ErrorCode.STALE_VERSION,
                        "Versão do registro de medida desatualizada. Recarregue antes de salvar.");
            }
            measurement.update(
                    command.takenAt(),
                    command.weightKg(),
                    command.clearWeightKg(),
                    command.heightCm(),
                    command.clearHeightCm(),
                    command.bodyFatPct(),
                    command.clearBodyFatPct(),
                    command.leanMassKg(),
                    command.clearLeanMassKg(),
                    command.waistCm(),
                    command.clearWaistCm(),
                    command.method(),
                    command.source(),
                    command.sharedFields(),
                    command.note(),
                    command.clearNote(),
                    now);
            return measurementRepository.updateCheckingVersion(
                    measurement, command.expectedVersion());
        });
    }

    @Override
    public void deleteMeasurement(DeleteMeasurementCommand command) {
        Instant now = timeProvider.now();
        transactionPort.executeInTransaction(() -> {
            BodyMeasurement measurement =
                    measurementRepository
                            .findActiveById(command.measurementId())
                            .orElseThrow(() ->
                                    new HealthException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Registro de medida não encontrado."));
            if (!measurement.studentId().equals(command.studentId())) {
                throw new HealthException(
                        ErrorCode.FORBIDDEN,
                        "Você não possui permissão para remover este registro de medida.");
            }
            if (measurement.version() != command.expectedVersion()) {
                throw new HealthException(
                        ErrorCode.STALE_VERSION,
                        "Versão do registro de medida desatualizada. Recarregue antes de excluir.");
            }
            measurement.markDeleted(now);
            measurementRepository.updateCheckingVersion(measurement, command.expectedVersion());
            auditUseCase.record(
                    new RecordAuditUseCase.RecordAuditCommand(
                            command.studentId(),
                            "HEALTH_MEASUREMENT_DELETED",
                            "HEALTH_MEASUREMENT",
                            measurement.id().toString(),
                            AuditOutcome.SUCCESS,
                            "self-delete",
                            command.traceId()));
            return null;
        });
    }

    @Override
    public List<GoalProgressView> listMyGoals(UUID studentId) {
        List<PrivateHealthGoal> goals = goalRepository.findByStudentId(studentId);
        if (goals.isEmpty()) {
            return List.of();
        }
        Optional<BodyMeasurement> latestMeasurement =
                measurementRepository.findLatestActiveByStudent(studentId);
        Map<UUID, GoalReflectionRepository.ReflectionStats> statsByGoal =
                reflectionRepository.summarizeByStudent(studentId);

        List<GoalProgressView> views = new ArrayList<>(goals.size());
        for (PrivateHealthGoal goal : goals) {
            GoalReflectionRepository.ReflectionStats stats =
                    statsByGoal.getOrDefault(
                            goal.id(), new GoalReflectionRepository.ReflectionStats(0L, null));
            BigDecimal latestVal =
                    latestMeasurement.map(m -> extractMetricForGoal(goal.kind(), m)).orElse(null);
            LocalDate latestDate = latestVal != null ? latestMeasurement.get().localDate() : null;
            views.add(
                    new GoalProgressView(
                            goal,
                            latestVal,
                            latestDate,
                            stats.count(),
                            stats.lastReflectionDate()));
        }
        return List.copyOf(views);
    }

    @Override
    public PrivateHealthGoal createGoal(CreateGoalCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            String tz = resolveTimezone(null, command.studentId());
            LocalDate startDate =
                    command.startDate() != null
                            ? command.startDate()
                            : now.atZone(ZoneId.of(tz)).toLocalDate();
            PrivateHealthGoal goal =
                    PrivateHealthGoal.create(
                            command.studentId(),
                            command.kind(),
                            command.title(),
                            command.privateTargetValue(),
                            command.unit(),
                            startDate,
                            command.targetDate(),
                            command.note(),
                            now);
            return goalRepository.insert(goal);
        });
    }

    @Override
    public PrivateHealthGoal updateGoal(UpdateGoalCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            PrivateHealthGoal goal =
                    goalRepository
                            .findById(command.goalId())
                            .orElseThrow(() ->
                                    new HealthException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Objetivo pessoal não encontrado."));
            if (!goal.studentId().equals(command.studentId())) {
                throw new HealthException(
                        ErrorCode.FORBIDDEN,
                        "Você não possui permissão para editar este objetivo pessoal.");
            }
            if (goal.version() != command.expectedVersion()) {
                throw new HealthException(
                        ErrorCode.STALE_VERSION,
                        "Versão do objetivo pessoal desatualizada. Recarregue antes de salvar.");
            }
            goal.update(
                    command.title(),
                    command.privateTargetValue(),
                    command.clearTargetValue(),
                    command.unit(),
                    command.status(),
                    command.targetDate(),
                    command.clearTargetDate(),
                    command.note(),
                    command.clearNote(),
                    now);
            return goalRepository.updateCheckingVersion(goal, command.expectedVersion());
        });
    }

    @Override
    public GoalReflection recordGoalReflection(RecordGoalReflectionCommand command) {
        if (command.idempotencyKey() == null) {
            throw new HealthException(
                    ErrorCode.VALIDATION_ERROR,
                    "Cabeçalho Idempotency-Key é obrigatório para registrar reflexão.");
        }
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            PrivateHealthGoal goal =
                    goalRepository
                            .findById(command.goalId())
                            .orElseThrow(() ->
                                    new HealthException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Objetivo pessoal não encontrado."));
            if (!goal.studentId().equals(command.studentId())) {
                throw new HealthException(
                        ErrorCode.FORBIDDEN,
                        "Somente o titular do objetivo pode registrar reflexões.");
            }
            Optional<GoalReflection> existing =
                    reflectionRepository.findByGoalAndIdempotencyKey(
                            goal.id(), command.idempotencyKey());
            if (existing.isPresent()) {
                return existing.get();
            }

            String tz = resolveTimezone(null, command.studentId());
            LocalDate effectiveDate =
                    command.reflectionDate() != null
                            ? command.reflectionDate()
                            : now.atZone(ZoneId.of(tz)).toLocalDate();

            GoalReflection reflection =
                    GoalReflection.create(
                            goal.id(),
                            command.studentId(),
                            effectiveDate,
                            command.note(),
                            command.moodTag(),
                            command.requestNeutralCredit(),
                            command.idempotencyKey(),
                            now);
            GoalReflection saved = reflectionRepository.insert(reflection);

            if (saved.requestNeutralCredit()) {
                outboxPublisher.publish(
                        new DomainEventEnvelope(
                                UUID.randomUUID(),
                                "ReflectionRecorded.v1",
                                1,
                                saved.id(),
                                now,
                                command.traceId() != null ? command.traceId() : "health",
                                Map.of(
                                        "studentId", saved.studentId().toString(),
                                        "logId", saved.id().toString(),
                                        "occurredAt", saved.createdAt().toString())));
            }
            return saved;
        });
    }

    @Override
    public SharedHealthSummaryView getSharedHealthSummary(SharedHealthSummaryQuery query) {
        if (!featureSettings.healthDataSharingEnabled()) {
            throw new HealthException(
                    ErrorCode.SERVICE_UNAVAILABLE,
                    "Compartilhamento de dados de saúde está desativado pelo gate ADR-08.");
        }
        Actor actor = query.actor();
        boolean isCoach = isRole(actor, "COACH");
        boolean isNutritionist = isRole(actor, "NUTRITIONIST");
        if (!isCoach && !isNutritionist) {
            throw new HealthException(
                    ErrorCode.FORBIDDEN,
                    "Acesso restrito a treinador vinculado ou nutricionista habilitado.");
        }
        Instant now = timeProvider.now();
        if (!accessPort.studentExists(query.studentId())) {
            throw new HealthException(ErrorCode.RESOURCE_NOT_FOUND, "Aluno não encontrado.");
        }
        if (isCoach
                && !isNutritionist
                && !accessPort.hasActiveCoachLink(actor.actorId(), query.studentId(), now)) {
            throw new HealthException(
                    ErrorCode.FORBIDDEN,
                    "Treinador sem vínculo ativo não possui acesso ao resumo compartilhado deste"
                            + " aluno.");
        }
        if (!accessPort.hasActiveHealthDataSharingConsent(query.studentId())) {
            throw new HealthException(
                    ErrorCode.FORBIDDEN,
                    "Aluno não concedeu ou revogou o consentimento HEALTH_DATA_SHARING.");
        }
        if (query.fromDate() != null
                && query.toDate() != null
                && query.toDate().isBefore(query.fromDate())) {
            throw new HealthException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Data final não pode ser anterior à data inicial.");
        }

        List<BodyMeasurement> raw =
                measurementRepository.findActiveByStudentDateRange(
                        query.studentId(), query.fromDate(), query.toDate());

        EnumSet<HealthShareableField> authorizedPresent =
                EnumSet.noneOf(HealthShareableField.class);
        List<SharedMeasurementPoint> points = new ArrayList<>();
        for (BodyMeasurement m : raw) {
            Set<HealthShareableField> allowed = m.sharedFields();
            if (allowed.isEmpty()) {
                continue;
            }
            BigDecimal weight =
                    allowed.contains(HealthShareableField.WEIGHT_KG) ? m.weightKg() : null;
            BigDecimal height =
                    allowed.contains(HealthShareableField.HEIGHT_CM) ? m.heightCm() : null;
            BigDecimal bodyFat =
                    allowed.contains(HealthShareableField.BODY_FAT_PCT) ? m.bodyFatPct() : null;
            BigDecimal leanMass =
                    allowed.contains(HealthShareableField.LEAN_MASS_KG) ? m.leanMassKg() : null;
            BigDecimal waist = allowed.contains(HealthShareableField.WAIST_CM) ? m.waistCm() : null;

            EnumSet<HealthShareableField> pointFields = EnumSet.noneOf(HealthShareableField.class);
            if (weight != null) {
                pointFields.add(HealthShareableField.WEIGHT_KG);
            }
            if (height != null) {
                pointFields.add(HealthShareableField.HEIGHT_CM);
            }
            if (bodyFat != null) {
                pointFields.add(HealthShareableField.BODY_FAT_PCT);
            }
            if (leanMass != null) {
                pointFields.add(HealthShareableField.LEAN_MASS_KG);
            }
            if (waist != null) {
                pointFields.add(HealthShareableField.WAIST_CM);
            }
            if (pointFields.isEmpty()) {
                continue;
            }
            authorizedPresent.addAll(pointFields);
            points.add(
                    new SharedMeasurementPoint(
                            m.id(),
                            m.localDate(),
                            m.takenAt(),
                            m.method(),
                            m.source(),
                            Set.copyOf(pointFields),
                            weight,
                            height,
                            bodyFat,
                            leanMass,
                            waist));
        }

        auditUseCase.record(
                new RecordAuditUseCase.RecordAuditCommand(
                        actor.actorId(),
                        "HEALTH_SHARED_SUMMARY_VIEWED",
                        "HEALTH_SUMMARY",
                        query.studentId().toString(),
                        AuditOutcome.SUCCESS,
                        "points=" + points.size(),
                        query.traceId()));

        return new SharedHealthSummaryView(
                query.studentId(),
                query.fromDate(),
                query.toDate(),
                points.size(),
                Set.copyOf(authorizedPresent),
                List.copyOf(points));
    }

    private static BigDecimal extractMetricForGoal(HealthGoalKind kind, BodyMeasurement m) {
        return switch (kind) {
            case WEIGHT_KG -> m.weightKg();
            case BODY_FAT_PCT -> m.bodyFatPct();
            case LEAN_MASS_KG -> m.leanMassKg();
            case WAIST_CM -> m.waistCm();
            case ROUTINE_CONSISTENCY, ENERGY_WELLBEING, CUSTOM -> null;
        };
    }

    private static boolean isRole(Actor actor, String role) {
        return actor != null && actor.roles() != null && actor.roles().contains(role);
    }

    private String resolveTimezone(String requested, UUID studentId) {
        if (requested != null && !requested.isBlank()) {
            return requested.trim();
        }
        return accessPort
                .findAccountTimezone(studentId)
                .filter(tz -> !tz.isBlank())
                .orElse(DEFAULT_TIMEZONE);
    }

    private static int normalizeLimit(int requested) {
        if (requested < 1) {
            return 20;
        }
        return Math.min(requested, 100);
    }

    private static String encodeCursor(Instant ts, UUID id) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString((ts.toString() + "|" + id).getBytes(StandardCharsets.UTF_8));
    }

    private static DecodedCursor decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new DecodedCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException ex) {
            throw new HealthException(ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private record DecodedCursor(Instant ts, UUID id) {}
}
