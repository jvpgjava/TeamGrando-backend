package io.github.jvpgjava.teamgrando.progression.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.progression.application.port.in.ProgressionUseCase;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionAccessPort;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionProjectionRepository;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionSourcePort;
import io.github.jvpgjava.teamgrando.progression.domain.exception.ProgressionException;
import io.github.jvpgjava.teamgrando.progression.domain.model.CompletedSetSample;
import io.github.jvpgjava.teamgrando.progression.domain.model.DailyExerciseMetric;
import io.github.jvpgjava.teamgrando.progression.domain.model.ExerciseProgressionReport;
import io.github.jvpgjava.teamgrando.progression.domain.service.ProgressionCalculator;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ProgressionService implements ProgressionUseCase {

    private final ProgressionSourcePort sourcePort;
    private final ProgressionProjectionRepository projectionRepository;
    private final ProgressionAccessPort accessPort;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public ProgressionService(
            ProgressionSourcePort sourcePort,
            ProgressionProjectionRepository projectionRepository,
            ProgressionAccessPort accessPort,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.sourcePort = sourcePort;
        this.projectionRepository = projectionRepository;
        this.accessPort = accessPort;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public ProgressionOverview getMyProgression(MyProgressionQuery query) {
        validateDateRange(query.from(), query.to());
        return computeOverview(query.studentId(), query.exerciseId(), query.from(), query.to());
    }

    @Override
    public ProgressionOverview getStudentProgressionForCoach(CoachProgressionQuery query) {
        requireCoachOrOwner(query.actorRoles(), query.mfaEnrollmentRequired());
        Instant now = timeProvider.now();
        if (!isOwner(query.actorRoles())
                && !accessPort.hasActiveCoachLink(query.actorId(), query.studentId(), now)) {
            throw new ProgressionException(
                    ErrorCode.FORBIDDEN,
                    "Treinador sem vínculo ativo não pode consultar a progressão deste aluno.");
        }
        validateDateRange(query.from(), query.to());
        return computeOverview(query.studentId(), query.exerciseId(), query.from(), query.to());
    }

    @Override
    public boolean rebuildForEvent(RebuildEventCommand command) {
        Instant startedAt = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            if (command.sourceEventId() != null
                    && projectionRepository.existsRebuildForEvent(command.sourceEventId())) {
                return false;
            }
            List<CompletedSetSample> allSamples =
                    sourcePort.findCompletedSetSamples(command.studentId(), null, null, null);
            List<DailyExerciseMetric> dailyMetrics =
                    ProgressionCalculator.computeDailyMetrics(command.studentId(), allSamples);
            Instant finishedAt = timeProvider.now();
            projectionRepository.replaceDailyMetricsForStudent(
                    command.studentId(), dailyMetrics, finishedAt);
            projectionRepository.recordRebuildJob(
                    UUID.randomUUID(),
                    command.studentId(),
                    command.sessionId(),
                    command.sourceEventId(),
                    "COMPLETED",
                    command.reason() != null ? command.reason() : "event-rebuild",
                    startedAt,
                    finishedAt);
            return true;
        });
    }

    private ProgressionOverview computeOverview(
            UUID studentId, UUID exerciseId, LocalDate from, LocalDate to) {
        List<CompletedSetSample> samples =
                sourcePort.findCompletedSetSamples(studentId, exerciseId, from, to);

        if (exerciseId != null) {
            ProgressionSourcePort.ExerciseMeta meta =
                    sourcePort
                            .findExerciseMeta(exerciseId)
                            .orElseThrow(() ->
                                    new ProgressionException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Exercício não encontrado."));
            ExerciseProgressionReport report =
                    ProgressionCalculator.computeExerciseReport(
                            meta.id(), meta.name(), meta.modality(), samples);
            return new ProgressionOverview(studentId, from, to, List.of(report));
        }

        Map<UUID, List<CompletedSetSample>> byExercise = new LinkedHashMap<>();
        for (CompletedSetSample s : samples) {
            byExercise.computeIfAbsent(s.exerciseId(), ignored -> new ArrayList<>()).add(s);
        }

        List<ExerciseProgressionReport> reports = new ArrayList<>();
        for (Map.Entry<UUID, List<CompletedSetSample>> entry : byExercise.entrySet()) {
            CompletedSetSample first = entry.getValue().getFirst();
            reports.add(
                    ProgressionCalculator.computeExerciseReport(
                            first.exerciseId(),
                            first.exerciseName(),
                            first.modality(),
                            entry.getValue()));
        }
        return new ProgressionOverview(studentId, from, to, List.copyOf(reports));
    }

    private static void validateDateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new ProgressionException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Intervalo de datas inválido: 'to' não pode ser anterior a 'from'.");
        }
    }

    private static boolean isOwner(Set<String> roles) {
        return roles != null && roles.contains("OWNER");
    }

    private static boolean isCoach(Set<String> roles) {
        return roles != null && roles.contains("COACH");
    }

    private static void requireCoachOrOwner(Set<String> roles, boolean mfaEnrollmentRequired) {
        if (!isOwner(roles) && !isCoach(roles)) {
            throw new ProgressionException(
                    ErrorCode.FORBIDDEN,
                    "Acesso permitido apenas para treinadores vinculados ou proprietários.");
        }
        if (isOwner(roles) && mfaEnrollmentRequired) {
            throw new ProgressionException(
                    ErrorCode.MFA_REQUIRED,
                    "Proprietários precisam concluir a verificação MFA para esta consulta.");
        }
    }
}
