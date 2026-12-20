package io.github.jvpgjava.teamgrando.progression;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.progression.application.port.in.ProgressionUseCase;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionAccessPort;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionProjectionRepository;
import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionSourcePort;
import io.github.jvpgjava.teamgrando.progression.application.usecase.ProgressionService;
import io.github.jvpgjava.teamgrando.progression.domain.exception.ProgressionException;
import io.github.jvpgjava.teamgrando.progression.domain.model.ComparisonStatus;
import io.github.jvpgjava.teamgrando.progression.domain.model.CompletedSetSample;
import io.github.jvpgjava.teamgrando.progression.domain.model.DailyExerciseMetric;
import io.github.jvpgjava.teamgrando.progression.domain.model.ExerciseProgressionReport;
import io.github.jvpgjava.teamgrando.progression.domain.service.ProgressionCalculator;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class ProgressionDomainAndApplicationTest {

    @Test
    void calculatorHandlesVolumeLoadRepsBothTradeOffMaintainedRegressionTimeAndMissingLoad() {
        UUID exId = UUID.randomUUID();
        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();
        Instant t1 = Instant.parse("2026-12-01T10:00:00Z");
        Instant t2 = Instant.parse("2026-12-05T10:00:00Z");
        LocalDate d1 = LocalDate.of(2026, 12, 1);
        LocalDate d2 = LocalDate.of(2026, 12, 5);

        // 1. Volume 3 x 10 x 40 kg = 1200.00 kg (excluding warmup and skipped) + FIRST_RECORD
        List<CompletedSetSample> volSamples =
                List.of(
                        extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                        extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                        extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                        extSample(s1, exId, t1, d1, 12, "20.00", true, false), // warmup excluded
                        extSample(s1, exId, t1, d1, 10, "40.00", false, true)); // skipped excluded
        ExerciseProgressionReport single =
                ProgressionCalculator.computeExerciseReport(
                        exId, "Supino", "EXTERNAL_WEIGHT", volSamples);
        assertThat(single.sampleCount()).isEqualTo(1);
        assertThat(single.validSetsTotal()).isEqualTo(3);
        assertThat(single.series().getFirst().volumeKg()).isEqualByComparingTo("1200.00");
        assertThat(single.latestComparison().status()).isEqualTo(ComparisonStatus.FIRST_RECORD);
        assertThat(single.personalRecords().bestSessionVolumeKg()).isEqualByComparingTo("1200.00");

        // 2. 40x10 -> 42.5x10 => LOAD_PROGRESSION (+2.50 kg)
        ExerciseProgressionReport loadProg =
                ProgressionCalculator.computeExerciseReport(
                        exId,
                        "Supino",
                        "EXTERNAL_WEIGHT",
                        List.of(
                                extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                                extSample(s2, exId, t2, d2, 10, "42.50", false, false)));
        assertThat(loadProg.latestComparison().status())
                .isEqualTo(ComparisonStatus.LOAD_PROGRESSION);
        assertThat(loadProg.latestComparison().loadDeltaKg()).isEqualByComparingTo("2.50");
        assertThat(loadProg.latestComparison().repsDelta()).isZero();

        // 3. 40x10 -> 40x12 => REPS_PROGRESSION (+2 reps)
        ExerciseProgressionReport repsProg =
                ProgressionCalculator.computeExerciseReport(
                        exId,
                        "Supino",
                        "EXTERNAL_WEIGHT",
                        List.of(
                                extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                                extSample(s2, exId, t2, d2, 12, "40.00", false, false)));
        assertThat(repsProg.latestComparison().status())
                .isEqualTo(ComparisonStatus.REPS_PROGRESSION);
        assertThat(repsProg.latestComparison().repsDelta()).isEqualTo(2);

        // 4. 40x10 -> 42.5x12 => BOTH_PROGRESSION
        ExerciseProgressionReport bothProg =
                ProgressionCalculator.computeExerciseReport(
                        exId,
                        "Supino",
                        "EXTERNAL_WEIGHT",
                        List.of(
                                extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                                extSample(s2, exId, t2, d2, 12, "42.50", false, false)));
        assertThat(bothProg.latestComparison().status())
                .isEqualTo(ComparisonStatus.BOTH_PROGRESSION);

        // 5. 40x10 -> 45x8 => TRADE_OFF (never labeled unequivocal improvement)
        ExerciseProgressionReport tradeOff =
                ProgressionCalculator.computeExerciseReport(
                        exId,
                        "Supino",
                        "EXTERNAL_WEIGHT",
                        List.of(
                                extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                                extSample(s2, exId, t2, d2, 8, "45.00", false, false)));
        assertThat(tradeOff.latestComparison().status()).isEqualTo(ComparisonStatus.TRADE_OFF);
        assertThat(tradeOff.latestComparison().summary()).contains("trade-off");

        // 6. MAINTAINED and REGRESSION
        ExerciseProgressionReport maintained =
                ProgressionCalculator.computeExerciseReport(
                        exId,
                        "Supino",
                        "EXTERNAL_WEIGHT",
                        List.of(
                                extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                                extSample(s2, exId, t2, d2, 10, "40.00", false, false)));
        assertThat(maintained.latestComparison().status()).isEqualTo(ComparisonStatus.MAINTAINED);

        ExerciseProgressionReport regression =
                ProgressionCalculator.computeExerciseReport(
                        exId,
                        "Supino",
                        "EXTERNAL_WEIGHT",
                        List.of(
                                extSample(s1, exId, t1, d1, 10, "42.50", false, false),
                                extSample(s2, exId, t2, d2, 10, "40.00", false, false)));
        assertThat(regression.latestComparison().status()).isEqualTo(ComparisonStatus.REGRESSION);

        // 7. Unknown load (null) -> NOT_COMPARABLE and volumeKg == null (not inferred!)
        ExerciseProgressionReport missingLoad =
                ProgressionCalculator.computeExerciseReport(
                        exId,
                        "Supino",
                        "EXTERNAL_WEIGHT",
                        List.of(
                                extSample(s1, exId, t1, d1, 10, "40.00", false, false),
                                extSample(s2, exId, t2, d2, 10, null, false, false)));
        assertThat(missingLoad.latestComparison().status())
                .isEqualTo(ComparisonStatus.NOT_COMPARABLE);
        assertThat(missingLoad.missingLoadSetsTotal()).isEqualTo(1);
        assertThat(missingLoad.series().get(1).volumeKg()).isNull();

        // 8. Empty samples -> NOT_COMPARABLE
        ExerciseProgressionReport empty =
                ProgressionCalculator.computeExerciseReport(
                        exId, "Supino", "EXTERNAL_WEIGHT", List.of());
        assertThat(empty.sampleCount()).isZero();
        assertThat(empty.latestComparison().status()).isEqualTo(ComparisonStatus.NOT_COMPARABLE);

        // 9. TIME modality: duration progression, maintained, regression
        UUID timeEx = UUID.randomUUID();
        ExerciseProgressionReport timeProg =
                ProgressionCalculator.computeExerciseReport(
                        timeEx,
                        "Prancha",
                        "TIME",
                        List.of(
                                timeSample(s1, timeEx, t1, d1, 45),
                                timeSample(s2, timeEx, t2, d2, 60)));
        assertThat(timeProg.latestComparison().status())
                .isEqualTo(ComparisonStatus.DURATION_PROGRESSION);
        assertThat(timeProg.latestComparison().durationDeltaSeconds()).isEqualTo(15);
        assertThat(timeProg.personalRecords().maxDurationSeconds()).isEqualTo(60);

        ExerciseProgressionReport timeMaintained =
                ProgressionCalculator.computeExerciseReport(
                        timeEx,
                        "Prancha",
                        "TIME",
                        List.of(
                                timeSample(s1, timeEx, t1, d1, 60),
                                timeSample(s2, timeEx, t2, d2, 60)));
        assertThat(timeMaintained.latestComparison().status())
                .isEqualTo(ComparisonStatus.MAINTAINED);

        ExerciseProgressionReport timeReg =
                ProgressionCalculator.computeExerciseReport(
                        timeEx,
                        "Prancha",
                        "TIME",
                        List.of(
                                timeSample(s1, timeEx, t1, d1, 60),
                                timeSample(s2, timeEx, t2, d2, 45)));
        assertThat(timeReg.latestComparison().status()).isEqualTo(ComparisonStatus.REGRESSION);

        // 10. BODYWEIGHT without external load compares reps cleanly
        UUID bwEx = UUID.randomUUID();
        ExerciseProgressionReport bwProg =
                ProgressionCalculator.computeExerciseReport(
                        bwEx,
                        "Barra Fixa",
                        "BODYWEIGHT",
                        List.of(
                                new CompletedSetSample(
                                        s1,
                                        bwEx,
                                        "Barra Fixa",
                                        "BODYWEIGHT",
                                        t1,
                                        d1,
                                        8,
                                        null,
                                        null,
                                        false,
                                        false),
                                new CompletedSetSample(
                                        s2,
                                        bwEx,
                                        "Barra Fixa",
                                        "BODYWEIGHT",
                                        t2,
                                        d2,
                                        10,
                                        null,
                                        null,
                                        false,
                                        false)));
        assertThat(bwProg.latestComparison().status()).isEqualTo(ComparisonStatus.REPS_PROGRESSION);
        assertThat(bwProg.latestComparison().repsDelta()).isEqualTo(2);

        // 11. Daily metrics aggregation for projection
        List<DailyExerciseMetric> daily =
                ProgressionCalculator.computeDailyMetrics(UUID.randomUUID(), volSamples);
        assertThat(daily).hasSize(1);
        assertThat(daily.getFirst().volumeKg()).isEqualByComparingTo("1200.00");
        assertThat(daily.getFirst().validSets()).isEqualTo(3);
    }

    @Test
    void serviceEnforcesCoachLinkMfaDateValidationAndIdempotentRebuild() {
        Instant now = Instant.parse("2026-12-19T23:00:00Z");
        TimeProvider clock = () -> now;
        TransactionPort tx =
                new TransactionPort() {
                    @Override
                    public <T> T executeInTransaction(Supplier<T> action) {
                        return action.get();
                    }
                };

        UUID studentA = UUID.randomUUID();
        UUID coachA = UUID.randomUUID();
        UUID coachB = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID exId = UUID.randomUUID();

        List<CompletedSetSample> samples =
                List.of(
                        extSample(
                                UUID.randomUUID(),
                                exId,
                                Instant.parse("2026-12-10T10:00:00Z"),
                                LocalDate.of(2026, 12, 10),
                                10,
                                "40.00",
                                false,
                                false));

        ProgressionSourcePort sourcePort =
                new ProgressionSourcePort() {
                    @Override
                    public List<CompletedSetSample> findCompletedSetSamples(
                            UUID studentId, UUID exerciseId, LocalDate from, LocalDate to) {
                        return studentA.equals(studentId) ? samples : List.of();
                    }

                    @Override
                    public Optional<ExerciseMeta> findExerciseMeta(UUID exerciseId) {
                        return exId.equals(exerciseId)
                                ? Optional.of(new ExerciseMeta(exId, "Supino", "EXTERNAL_WEIGHT"))
                                : Optional.empty();
                    }
                };

        Set<UUID> processedEvents = new HashSet<>();
        Map<UUID, List<DailyExerciseMetric>> storedDaily = new HashMap<>();
        ProgressionProjectionRepository projectionRepo =
                new ProgressionProjectionRepository() {
                    @Override
                    public boolean existsRebuildForEvent(UUID sourceEventId) {
                        return processedEvents.contains(sourceEventId);
                    }

                    @Override
                    public void recordRebuildJob(
                            UUID jobId,
                            UUID studentId,
                            UUID sessionId,
                            UUID sourceEventId,
                            String status,
                            String reason,
                            Instant startedAt,
                            Instant finishedAt) {
                        if (sourceEventId != null) {
                            processedEvents.add(sourceEventId);
                        }
                    }

                    @Override
                    public void replaceDailyMetricsForStudent(
                            UUID studentId, List<DailyExerciseMetric> metrics, Instant rebuiltAt) {
                        storedDaily.put(studentId, metrics);
                    }

                    @Override
                    public List<DailyExerciseMetric> findDailyMetrics(
                            UUID studentId, UUID exerciseId, LocalDate from, LocalDate to) {
                        return storedDaily.getOrDefault(studentId, List.of());
                    }
                };

        ProgressionAccessPort accessPort =
                (coachId, studentId, t) -> coachA.equals(coachId) && studentA.equals(studentId);

        ProgressionService service =
                new ProgressionService(sourcePort, projectionRepo, accessPort, tx, clock);

        // Date range validation
        assertThatThrownBy(() ->
                        service.getMyProgression(
                                new ProgressionUseCase.MyProgressionQuery(
                                        studentA,
                                        null,
                                        LocalDate.of(2026, 12, 20),
                                        LocalDate.of(2026, 12, 10))))
                .isInstanceOf(ProgressionException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.UNPROCESSABLE_ENTITY);

        // Missing exercise -> 404
        assertThatThrownBy(() ->
                        service.getMyProgression(
                                new ProgressionUseCase.MyProgressionQuery(
                                        studentA, UUID.randomUUID(), null, null)))
                .isInstanceOf(ProgressionException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);

        // Student/unlinked coach/owner without MFA blocked
        assertThatThrownBy(() ->
                        service.getStudentProgressionForCoach(
                                new ProgressionUseCase.CoachProgressionQuery(
                                        studentA,
                                        Set.of("STUDENT"),
                                        false,
                                        studentA,
                                        null,
                                        null,
                                        null)))
                .isInstanceOf(ProgressionException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        assertThatThrownBy(() ->
                        service.getStudentProgressionForCoach(
                                new ProgressionUseCase.CoachProgressionQuery(
                                        coachB,
                                        Set.of("COACH"),
                                        false,
                                        studentA,
                                        null,
                                        null,
                                        null)))
                .isInstanceOf(ProgressionException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.FORBIDDEN);

        assertThatThrownBy(() ->
                        service.getStudentProgressionForCoach(
                                new ProgressionUseCase.CoachProgressionQuery(
                                        ownerId,
                                        Set.of("OWNER"),
                                        true,
                                        studentA,
                                        null,
                                        null,
                                        null)))
                .isInstanceOf(ProgressionException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.MFA_REQUIRED);

        // Linked coach and owner with MFA succeed
        assertThat(
                        service.getStudentProgressionForCoach(
                                        new ProgressionUseCase.CoachProgressionQuery(
                                                coachA,
                                                Set.of("COACH"),
                                                false,
                                                studentA,
                                                exId,
                                                null,
                                                null))
                                .exercises())
                .hasSize(1);
        assertThat(
                        service.getStudentProgressionForCoach(
                                        new ProgressionUseCase.CoachProgressionQuery(
                                                ownerId,
                                                Set.of("OWNER"),
                                                false,
                                                studentA,
                                                null,
                                                null,
                                                null))
                                .exercises())
                .hasSize(1);

        // Idempotent event rebuild executes exactly once per eventId
        UUID eventId = UUID.randomUUID();
        assertThat(
                        service.rebuildForEvent(
                                new ProgressionUseCase.RebuildEventCommand(
                                        studentA,
                                        UUID.randomUUID(),
                                        eventId,
                                        "WorkoutCorrected.v1")))
                .isTrue();
        assertThat(
                        service.rebuildForEvent(
                                new ProgressionUseCase.RebuildEventCommand(
                                        studentA,
                                        UUID.randomUUID(),
                                        eventId,
                                        "WorkoutCorrected.v1")))
                .isFalse();
        assertThat(storedDaily.get(studentA)).hasSize(1);
    }

    private static CompletedSetSample extSample(
            UUID sessionId,
            UUID exId,
            Instant finishedAt,
            LocalDate date,
            Integer reps,
            String loadKg,
            boolean warmup,
            boolean skipped) {
        return new CompletedSetSample(
                sessionId,
                exId,
                "Supino",
                "EXTERNAL_WEIGHT",
                finishedAt,
                date,
                reps,
                loadKg != null ? new BigDecimal(loadKg) : null,
                null,
                warmup,
                skipped);
    }

    private static CompletedSetSample timeSample(
            UUID sessionId, UUID exId, Instant finishedAt, LocalDate date, Integer seconds) {
        return new CompletedSetSample(
                sessionId,
                exId,
                "Prancha",
                "TIME",
                finishedAt,
                date,
                null,
                null,
                seconds,
                false,
                false);
    }
}
