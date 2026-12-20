package io.github.jvpgjava.teamgrando.progression.domain.service;

import io.github.jvpgjava.teamgrando.progression.domain.model.ComparisonStatus;
import io.github.jvpgjava.teamgrando.progression.domain.model.CompletedSetSample;
import io.github.jvpgjava.teamgrando.progression.domain.model.DailyExerciseMetric;
import io.github.jvpgjava.teamgrando.progression.domain.model.ExerciseProgressionReport;
import io.github.jvpgjava.teamgrando.progression.domain.model.ExerciseProgressionReport.PersonalRecords;
import io.github.jvpgjava.teamgrando.progression.domain.model.ExerciseProgressionReport.ProgressionComparison;
import io.github.jvpgjava.teamgrando.progression.domain.model.ExerciseProgressionReport.SessionSeriesPoint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ProgressionCalculator {

    private static final String MODALITY_TIME = "TIME";
    private static final String MODALITY_EXTERNAL = "EXTERNAL_WEIGHT";

    private ProgressionCalculator() {}

    public static ExerciseProgressionReport computeExerciseReport(
            UUID exerciseId,
            String exerciseName,
            String modality,
            List<CompletedSetSample> rawSamples) {
        List<CompletedSetSample> eligible =
                rawSamples.stream()
                        .filter(CompletedSetSample::isEligibleForMetrics)
                        .filter(s -> modality.equals(s.modality()))
                        .sorted(
                                Comparator.comparing(CompletedSetSample::finishedAt)
                                        .thenComparing(CompletedSetSample::sessionId))
                        .toList();

        if (eligible.isEmpty()) {
            return new ExerciseProgressionReport(
                    exerciseId,
                    exerciseName,
                    modality,
                    0,
                    0,
                    0,
                    List.of(),
                    new ProgressionComparison(
                            ComparisonStatus.NOT_COMPARABLE,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            "Sem amostras válidas no período selecionado."),
                    emptyPrs());
        }

        Map<UUID, List<CompletedSetSample>> bySession = new LinkedHashMap<>();
        for (CompletedSetSample sample : eligible) {
            bySession.computeIfAbsent(sample.sessionId(), ignored -> new ArrayList<>()).add(sample);
        }

        List<SessionSeriesPoint> series = new ArrayList<>();
        int totalValidSets = 0;
        int totalMissingLoadSets = 0;

        BigDecimal prLoad = null;
        Integer prLoadReps = null;
        LocalDate prLoadDate = null;

        Integer prReps = null;
        BigDecimal prRepsLoad = null;
        LocalDate prRepsDate = null;

        BigDecimal prVolume = null;
        LocalDate prVolumeDate = null;

        Integer prDuration = null;
        LocalDate prDurationDate = null;

        for (Map.Entry<UUID, List<CompletedSetSample>> entry : bySession.entrySet()) {
            List<CompletedSetSample> sessionSets = entry.getValue();
            LocalDate date = sessionSets.getFirst().metricDate();
            SessionAggregate agg = aggregateSession(modality, sessionSets);
            if (agg.validSets == 0 && agg.missingLoadSets == 0) {
                continue;
            }
            totalValidSets += agg.validSets;
            totalMissingLoadSets += agg.missingLoadSets;

            series.add(
                    new SessionSeriesPoint(
                            entry.getKey(),
                            date,
                            agg.validSets,
                            agg.missingLoadSets,
                            agg.volumeKg,
                            agg.topLoadKg,
                            agg.topLoadReps,
                            agg.maxReps,
                            agg.maxRepsLoadKg,
                            agg.maxDurationSeconds));

            if (agg.topLoadKg != null
                    && (prLoad == null
                            || agg.topLoadKg.compareTo(prLoad) > 0
                            || (agg.topLoadKg.compareTo(prLoad) == 0
                                    && agg.topLoadReps != null
                                    && (prLoadReps == null || agg.topLoadReps > prLoadReps)))) {
                prLoad = agg.topLoadKg;
                prLoadReps = agg.topLoadReps;
                prLoadDate = date;
            }
            if (agg.maxReps != null
                    && (prReps == null
                            || agg.maxReps > prReps
                            || (agg.maxReps.equals(prReps)
                                    && agg.maxRepsLoadKg != null
                                    && (prRepsLoad == null
                                            || agg.maxRepsLoadKg.compareTo(prRepsLoad) > 0)))) {
                prReps = agg.maxReps;
                prRepsLoad = agg.maxRepsLoadKg;
                prRepsDate = date;
            }
            if (agg.volumeKg != null
                    && (prVolume == null || agg.volumeKg.compareTo(prVolume) > 0)) {
                prVolume = agg.volumeKg;
                prVolumeDate = date;
            }
            if (agg.maxDurationSeconds != null
                    && (prDuration == null || agg.maxDurationSeconds > prDuration)) {
                prDuration = agg.maxDurationSeconds;
                prDurationDate = date;
            }
        }

        ProgressionComparison comparison = computeLatestComparison(modality, series, bySession);

        PersonalRecords prs =
                new PersonalRecords(
                        prLoad,
                        prLoadReps,
                        prLoadDate,
                        prReps,
                        prRepsLoad,
                        prRepsDate,
                        prVolume,
                        prVolumeDate,
                        prDuration,
                        prDurationDate);

        return new ExerciseProgressionReport(
                exerciseId,
                exerciseName,
                modality,
                series.size(),
                totalValidSets,
                totalMissingLoadSets,
                List.copyOf(series),
                comparison,
                prs);
    }

    public static List<DailyExerciseMetric> computeDailyMetrics(
            UUID studentId, List<CompletedSetSample> rawSamples) {
        Map<DailyKey, List<CompletedSetSample>> grouped = new LinkedHashMap<>();
        for (CompletedSetSample s : rawSamples) {
            if (!s.isEligibleForMetrics()) {
                continue;
            }
            grouped.computeIfAbsent(
                            new DailyKey(s.exerciseId(), s.metricDate(), s.modality()),
                            ignored -> new ArrayList<>())
                    .add(s);
        }

        List<DailyExerciseMetric> metrics = new ArrayList<>();
        for (Map.Entry<DailyKey, List<CompletedSetSample>> entry : grouped.entrySet()) {
            DailyKey key = entry.getKey();
            List<CompletedSetSample> sets = entry.getValue();
            Set<UUID> sessions = new HashSet<>();
            for (CompletedSetSample s : sets) {
                sessions.add(s.sessionId());
            }
            SessionAggregate agg = aggregateSession(key.modality(), sets);
            metrics.add(
                    new DailyExerciseMetric(
                            studentId,
                            key.exerciseId(),
                            key.metricDate(),
                            key.modality(),
                            sessions.size(),
                            agg.validSets,
                            agg.missingLoadSets,
                            agg.volumeKg,
                            agg.topLoadKg,
                            agg.topLoadReps,
                            agg.maxReps,
                            agg.maxRepsLoadKg,
                            agg.maxDurationSeconds));
        }
        return List.copyOf(metrics);
    }

    static ProgressionComparison computeLatestComparison(
            String modality,
            List<SessionSeriesPoint> series,
            Map<UUID, List<CompletedSetSample>> bySession) {
        if (series.isEmpty()) {
            return new ProgressionComparison(
                    ComparisonStatus.NOT_COMPARABLE,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    "Sem séries válidas comparáveis no período.");
        }
        if (series.size() == 1) {
            SessionSeriesPoint only = series.getFirst();
            return new ProgressionComparison(
                    ComparisonStatus.FIRST_RECORD,
                    null,
                    only.date(),
                    null,
                    null,
                    null,
                    null,
                    "Primeiro registro válido; sem linha de base anterior para comparação.");
        }

        SessionSeriesPoint previous = series.get(series.size() - 2);
        SessionSeriesPoint current = series.getLast();
        BigDecimal volumeDelta =
                previous.volumeKg() != null && current.volumeKg() != null
                        ? current.volumeKg()
                                .subtract(previous.volumeKg())
                                .setScale(2, RoundingMode.HALF_UP)
                        : null;

        if (MODALITY_TIME.equals(modality)) {
            if (previous.maxDurationSeconds() == null || current.maxDurationSeconds() == null) {
                return new ProgressionComparison(
                        ComparisonStatus.NOT_COMPARABLE,
                        previous.date(),
                        current.date(),
                        null,
                        null,
                        null,
                        null,
                        "Sem duração válida comparável entre as sessões.");
            }
            int deltaSec = current.maxDurationSeconds() - previous.maxDurationSeconds();
            if (deltaSec > 0) {
                return new ProgressionComparison(
                        ComparisonStatus.DURATION_PROGRESSION,
                        previous.date(),
                        current.date(),
                        null,
                        null,
                        deltaSec,
                        null,
                        "Aumento de duração de +" + deltaSec + " s.");
            }
            if (deltaSec == 0) {
                return new ProgressionComparison(
                        ComparisonStatus.MAINTAINED,
                        previous.date(),
                        current.date(),
                        null,
                        null,
                        0,
                        null,
                        "Duração mantida em relação à sessão anterior.");
            }
            return new ProgressionComparison(
                    ComparisonStatus.REGRESSION,
                    previous.date(),
                    current.date(),
                    null,
                    null,
                    deltaSec,
                    null,
                    "Variação de duração de " + deltaSec + " s em relação à sessão anterior.");
        }

        List<CompletedSetSample> prevSets = bySession.getOrDefault(previous.sessionId(), List.of());
        List<CompletedSetSample> currSets = bySession.getOrDefault(current.sessionId(), List.of());

        SetMetric prevBest = selectRepresentativeSet(modality, prevSets);
        SetMetric currBest = selectRepresentativeSet(modality, currSets);

        if (prevBest == null || currBest == null) {
            return new ProgressionComparison(
                    ComparisonStatus.NOT_COMPARABLE,
                    previous.date(),
                    current.date(),
                    null,
                    null,
                    null,
                    volumeDelta,
                    "Sem par comparável com carga e repetições válidas.");
        }

        if (prevBest.loadKg == null || currBest.loadKg == null) {
            if (MODALITY_EXTERNAL.equals(modality)) {
                return new ProgressionComparison(
                        ComparisonStatus.NOT_COMPARABLE,
                        previous.date(),
                        current.date(),
                        null,
                        null,
                        null,
                        volumeDelta,
                        "Carga não informada em uma das sessões; comparação não inferida.");
            }
            int repsDelta = currBest.reps - prevBest.reps;
            ComparisonStatus status =
                    repsDelta > 0
                            ? ComparisonStatus.REPS_PROGRESSION
                            : (repsDelta == 0
                                    ? ComparisonStatus.MAINTAINED
                                    : ComparisonStatus.REGRESSION);
            return new ProgressionComparison(
                    status,
                    previous.date(),
                    current.date(),
                    null,
                    repsDelta,
                    null,
                    volumeDelta,
                    "Variação de repetições: " + (repsDelta >= 0 ? "+" : "") + repsDelta + ".");
        }

        int loadCmp = currBest.loadKg.compareTo(prevBest.loadKg);
        int repsCmp = Integer.compare(currBest.reps, prevBest.reps);
        BigDecimal loadDelta =
                currBest.loadKg.subtract(prevBest.loadKg).setScale(2, RoundingMode.HALF_UP);
        int repsDelta = currBest.reps - prevBest.reps;

        if (loadCmp > 0 && repsCmp == 0) {
            return new ProgressionComparison(
                    ComparisonStatus.LOAD_PROGRESSION,
                    previous.date(),
                    current.date(),
                    loadDelta,
                    0,
                    null,
                    volumeDelta,
                    "Progressão de carga com mesmas repetições (+" + loadDelta + " kg).");
        }
        if (loadCmp == 0 && repsCmp > 0) {
            return new ProgressionComparison(
                    ComparisonStatus.REPS_PROGRESSION,
                    previous.date(),
                    current.date(),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    repsDelta,
                    null,
                    volumeDelta,
                    "Progressão de repetições na mesma carga (+" + repsDelta + " reps).");
        }
        if (loadCmp > 0 && repsCmp > 0) {
            return new ProgressionComparison(
                    ComparisonStatus.BOTH_PROGRESSION,
                    previous.date(),
                    current.date(),
                    loadDelta,
                    repsDelta,
                    null,
                    volumeDelta,
                    "Progressão simultânea de carga (+"
                            + loadDelta
                            + " kg) e repetições (+"
                            + repsDelta
                            + ").");
        }
        if (loadCmp == 0 && repsCmp == 0) {
            return new ProgressionComparison(
                    ComparisonStatus.MAINTAINED,
                    previous.date(),
                    current.date(),
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    0,
                    null,
                    volumeDelta,
                    "Carga e repetições mantidas em relação à sessão anterior.");
        }
        if ((loadCmp > 0 && repsCmp < 0) || (loadCmp < 0 && repsCmp > 0)) {
            return new ProgressionComparison(
                    ComparisonStatus.TRADE_OFF,
                    previous.date(),
                    current.date(),
                    loadDelta,
                    repsDelta,
                    null,
                    volumeDelta,
                    "Troca entre carga e repetições (trade-off); avaliar contexto e volume sem"
                            + " classificar como melhora inequívoca.");
        }
        return new ProgressionComparison(
                ComparisonStatus.REGRESSION,
                previous.date(),
                current.date(),
                loadDelta,
                repsDelta,
                null,
                volumeDelta,
                "Redução observada frente à sessão anterior.");
    }

    private static SetMetric selectRepresentativeSet(
            String modality, List<CompletedSetSample> sets) {
        SetMetric best = null;
        for (CompletedSetSample s : sets) {
            if (s.reps() == null || s.reps() <= 0) {
                continue;
            }
            if (MODALITY_EXTERNAL.equals(modality) && s.normalizedLoadKg() == null) {
                continue;
            }
            SetMetric candidate = new SetMetric(s.normalizedLoadKg(), s.reps());
            if (best == null || isHigherRepresentative(candidate, best)) {
                best = candidate;
            }
        }
        return best;
    }

    private static boolean isHigherRepresentative(SetMetric a, SetMetric b) {
        if (a.loadKg != null && b.loadKg != null) {
            int cmp = a.loadKg.compareTo(b.loadKg);
            if (cmp != 0) {
                return cmp > 0;
            }
        } else if (a.loadKg != null) {
            return true;
        } else if (b.loadKg != null) {
            return false;
        }
        return a.reps > b.reps;
    }

    private static SessionAggregate aggregateSession(
            String modality, List<CompletedSetSample> sets) {
        int validSets = 0;
        int missingLoadSets = 0;
        BigDecimal volume = BigDecimal.ZERO;
        boolean hasKnownVolumeSet = false;
        BigDecimal topLoad = null;
        Integer topLoadReps = null;
        Integer maxReps = null;
        BigDecimal maxRepsLoad = null;
        Integer maxDuration = null;

        for (CompletedSetSample s : sets) {
            if (MODALITY_TIME.equals(modality)) {
                if (s.durationSeconds() != null && s.durationSeconds() > 0) {
                    validSets++;
                    if (maxDuration == null || s.durationSeconds() > maxDuration) {
                        maxDuration = s.durationSeconds();
                    }
                }
                continue;
            }

            if (s.reps() == null || s.reps() <= 0) {
                continue;
            }
            validSets++;

            if (maxReps == null
                    || s.reps() > maxReps
                    || (s.reps().equals(maxReps)
                            && s.normalizedLoadKg() != null
                            && (maxRepsLoad == null
                                    || s.normalizedLoadKg().compareTo(maxRepsLoad) > 0))) {
                maxReps = s.reps();
                maxRepsLoad = s.normalizedLoadKg();
            }

            if (s.normalizedLoadKg() == null) {
                if (MODALITY_EXTERNAL.equals(modality)) {
                    missingLoadSets++;
                }
                continue;
            }

            if (topLoad == null
                    || s.normalizedLoadKg().compareTo(topLoad) > 0
                    || (s.normalizedLoadKg().compareTo(topLoad) == 0
                            && (topLoadReps == null || s.reps() > topLoadReps))) {
                topLoad = s.normalizedLoadKg();
                topLoadReps = s.reps();
            }

            if (MODALITY_EXTERNAL.equals(modality)) {
                BigDecimal setVol = s.normalizedLoadKg().multiply(BigDecimal.valueOf(s.reps()));
                volume = volume.add(setVol);
                hasKnownVolumeSet = true;
            }
        }

        BigDecimal finalVolume =
                hasKnownVolumeSet ? volume.setScale(2, RoundingMode.HALF_UP) : null;
        return new SessionAggregate(
                validSets,
                missingLoadSets,
                finalVolume,
                topLoad != null ? topLoad.setScale(2, RoundingMode.HALF_UP) : null,
                topLoadReps,
                maxReps,
                maxRepsLoad != null ? maxRepsLoad.setScale(2, RoundingMode.HALF_UP) : null,
                maxDuration);
    }

    private static PersonalRecords emptyPrs() {
        return new PersonalRecords(null, null, null, null, null, null, null, null, null, null);
    }

    private record DailyKey(UUID exerciseId, LocalDate metricDate, String modality) {}

    private record SetMetric(BigDecimal loadKg, int reps) {}

    private record SessionAggregate(
            int validSets,
            int missingLoadSets,
            BigDecimal volumeKg,
            BigDecimal topLoadKg,
            Integer topLoadReps,
            Integer maxReps,
            BigDecimal maxRepsLoadKg,
            Integer maxDurationSeconds) {}
}
