package io.github.jvpgjava.teamgrando.progression.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionProjectionRepository;
import io.github.jvpgjava.teamgrando.progression.domain.model.DailyExerciseMetric;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProgressionProjectionRepository implements ProgressionProjectionRepository {

    private final JdbcClient jdbc;

    public JdbcProgressionProjectionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean existsRebuildForEvent(UUID sourceEventId) {
        Long count =
                jdbc.sql(
                                "SELECT COUNT(*) FROM progression_rebuild_job WHERE source_event_id"
                                        + " = :eventId")
                        .param("eventId", sourceEventId)
                        .query(Long.class)
                        .single();
        return count != null && count > 0;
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
        jdbc.sql(
                        """
                        INSERT INTO progression_rebuild_job (
                            id, student_id, session_id, source_event_id, status, reason,
                            started_at, finished_at
                        ) VALUES (
                            :id, :studentId, :sessionId, :sourceEventId, :status, :reason,
                            :startedAt, :finishedAt
                        )
                        """)
                .param("id", jobId)
                .param("studentId", studentId)
                .param("sessionId", sessionId)
                .param("sourceEventId", sourceEventId)
                .param("status", status)
                .param("reason", reason)
                .param("startedAt", toOffset(startedAt))
                .param("finishedAt", toOffset(finishedAt))
                .update();
    }

    @Override
    public void replaceDailyMetricsForStudent(
            UUID studentId, List<DailyExerciseMetric> metrics, Instant rebuiltAt) {
        jdbc.sql("DELETE FROM progression_exercise_daily WHERE student_id = :studentId")
                .param("studentId", studentId)
                .update();
        for (DailyExerciseMetric m : metrics) {
            jdbc.sql(
                            """
                            INSERT INTO progression_exercise_daily (
                                student_id, exercise_id, metric_date, modality,
                                completed_sessions, valid_sets, missing_load_sets, volume_kg,
                                best_load_kg, best_load_reps, best_reps, best_reps_load_kg,
                                best_duration_seconds, rebuilt_at
                            ) VALUES (
                                :studentId, :exerciseId, :metricDate, :modality,
                                :completedSessions, :validSets, :missingLoadSets, :volumeKg,
                                :bestLoadKg, :bestLoadReps, :bestReps, :bestRepsLoadKg,
                                :bestDurationSeconds, :rebuiltAt
                            )
                            """)
                    .param("studentId", m.studentId())
                    .param("exerciseId", m.exerciseId())
                    .param("metricDate", m.metricDate())
                    .param("modality", m.modality())
                    .param("completedSessions", m.completedSessions())
                    .param("validSets", m.validSets())
                    .param("missingLoadSets", m.missingLoadSets())
                    .param("volumeKg", m.volumeKg())
                    .param("bestLoadKg", m.bestLoadKg())
                    .param("bestLoadReps", m.bestLoadReps())
                    .param("bestReps", m.bestReps())
                    .param("bestRepsLoadKg", m.bestRepsLoadKg())
                    .param("bestDurationSeconds", m.bestDurationSeconds())
                    .param("rebuiltAt", toOffset(rebuiltAt))
                    .update();
        }
    }

    @Override
    public List<DailyExerciseMetric> findDailyMetrics(
            UUID studentId, UUID exerciseId, LocalDate from, LocalDate to) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT student_id, exercise_id, metric_date, modality,
                               completed_sessions, valid_sets, missing_load_sets, volume_kg,
                               best_load_kg, best_load_reps, best_reps, best_reps_load_kg,
                               best_duration_seconds
                        FROM progression_exercise_daily
                        WHERE student_id = :studentId
                        """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("studentId", studentId);
        if (exerciseId != null) {
            sql.append(" AND exercise_id = :exerciseId ");
            params.put("exerciseId", exerciseId);
        }
        if (from != null) {
            sql.append(" AND metric_date >= :from ");
            params.put("from", from);
        }
        if (to != null) {
            sql.append(" AND metric_date <= :to ");
            params.put("to", to);
        }
        sql.append(" ORDER BY metric_date ASC, exercise_id ASC ");

        return jdbc.sql(sql.toString()).params(params).query(this::mapRow).list();
    }

    private DailyExerciseMetric mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new DailyExerciseMetric(
                rs.getObject("student_id", UUID.class),
                rs.getObject("exercise_id", UUID.class),
                rs.getObject("metric_date", LocalDate.class),
                rs.getString("modality"),
                rs.getInt("completed_sessions"),
                rs.getInt("valid_sets"),
                rs.getInt("missing_load_sets"),
                rs.getObject("volume_kg", BigDecimal.class),
                rs.getObject("best_load_kg", BigDecimal.class),
                rs.getObject("best_load_reps", Integer.class),
                rs.getObject("best_reps", Integer.class),
                rs.getObject("best_reps_load_kg", BigDecimal.class),
                rs.getObject("best_duration_seconds", Integer.class));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
