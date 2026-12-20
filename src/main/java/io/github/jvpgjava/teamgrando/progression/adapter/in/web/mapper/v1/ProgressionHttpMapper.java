package io.github.jvpgjava.teamgrando.progression.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1.ExerciseProgressionResponse;
import io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1.PersonalRecordsResponse;
import io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1.ProgressionComparisonResponse;
import io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1.ProgressionOverviewResponse;
import io.github.jvpgjava.teamgrando.progression.adapter.in.web.dto.v1.ProgressionSeriesPointResponse;
import io.github.jvpgjava.teamgrando.progression.application.port.in.ProgressionUseCase;
import io.github.jvpgjava.teamgrando.progression.domain.model.ExerciseProgressionReport;
import org.springframework.stereotype.Component;

@Component
public class ProgressionHttpMapper {

    public ProgressionOverviewResponse toResponse(ProgressionUseCase.ProgressionOverview overview) {
        return new ProgressionOverviewResponse(
                overview.studentId(),
                overview.from(),
                overview.to(),
                overview.exercises().stream().map(this::toExerciseResponse).toList());
    }

    private ExerciseProgressionResponse toExerciseResponse(ExerciseProgressionReport r) {
        ExerciseProgressionReport.ProgressionComparison c = r.latestComparison();
        ExerciseProgressionReport.PersonalRecords pr = r.personalRecords();
        return new ExerciseProgressionResponse(
                r.exerciseId(),
                r.exerciseName(),
                r.modality(),
                r.sampleCount(),
                r.validSetsTotal(),
                r.missingLoadSetsTotal(),
                r.series().stream()
                        .map(p ->
                                new ProgressionSeriesPointResponse(
                                        p.sessionId(),
                                        p.date(),
                                        p.validSets(),
                                        p.missingLoadSets(),
                                        p.volumeKg(),
                                        p.topLoadKg(),
                                        p.topLoadReps(),
                                        p.maxReps(),
                                        p.maxRepsLoadKg(),
                                        p.maxDurationSeconds()))
                        .toList(),
                new ProgressionComparisonResponse(
                        c.status().name(),
                        c.baselineDate(),
                        c.currentDate(),
                        c.loadDeltaKg(),
                        c.repsDelta(),
                        c.durationDeltaSeconds(),
                        c.volumeDeltaKg(),
                        c.summary()),
                new PersonalRecordsResponse(
                        pr.heaviestLoadKg(),
                        pr.heaviestLoadReps(),
                        pr.heaviestLoadDate(),
                        pr.maxReps(),
                        pr.maxRepsLoadKg(),
                        pr.maxRepsDate(),
                        pr.bestSessionVolumeKg(),
                        pr.bestSessionVolumeDate(),
                        pr.maxDurationSeconds(),
                        pr.maxDurationDate()));
    }
}
