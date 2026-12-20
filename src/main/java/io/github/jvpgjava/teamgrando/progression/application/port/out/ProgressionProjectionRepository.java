package io.github.jvpgjava.teamgrando.progression.application.port.out;

import io.github.jvpgjava.teamgrando.progression.domain.model.DailyExerciseMetric;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ProgressionProjectionRepository {

    boolean existsRebuildForEvent(UUID sourceEventId);

    void recordRebuildJob(
            UUID jobId,
            UUID studentId,
            UUID sessionId,
            UUID sourceEventId,
            String status,
            String reason,
            Instant startedAt,
            Instant finishedAt);

    void replaceDailyMetricsForStudent(
            UUID studentId, List<DailyExerciseMetric> metrics, Instant rebuiltAt);

    List<DailyExerciseMetric> findDailyMetrics(
            UUID studentId, UUID exerciseId, LocalDate from, LocalDate to);
}
