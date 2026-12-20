package io.github.jvpgjava.teamgrando.progression.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.progression.application.port.out.ProgressionSourcePort;
import io.github.jvpgjava.teamgrando.progression.domain.model.CompletedSetSample;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcProgressionSourceAdapter implements ProgressionSourcePort {

    private static final BigDecimal TWO = new BigDecimal("2");

    private final JdbcClient jdbc;

    public JdbcProgressionSourceAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<CompletedSetSample> findCompletedSetSamples(
            UUID studentId, UUID exerciseId, LocalDate from, LocalDate to) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT s.id AS session_id,
                               ws.exercise_id,
                               e.name AS exercise_name,
                               e.modality,
                               s.finished_at,
                               ws.reps,
                               ws.load_kg,
                               ws.load_mode,
                               ws.duration_seconds,
                               ws.warmup,
                               ws.skipped
                        FROM training_workout_session s
                        JOIN training_workout_set ws
                          ON ws.session_id = s.id AND ws.deleted_at IS NULL
                        JOIN training_exercise e
                          ON e.id = ws.exercise_id
                        WHERE s.student_id = :studentId
                          AND s.status = 'COMPLETED'
                          AND s.finished_at IS NOT NULL
                        """);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("studentId", studentId);
        if (exerciseId != null) {
            sql.append(" AND ws.exercise_id = :exerciseId ");
            params.put("exerciseId", exerciseId);
        }
        if (from != null) {
            sql.append(" AND s.finished_at >= :fromTs ");
            params.put("fromTs", from.atStartOfDay().atOffset(ZoneOffset.UTC));
        }
        if (to != null) {
            sql.append(" AND s.finished_at < :toExclusiveTs ");
            params.put("toExclusiveTs", to.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC));
        }
        sql.append(" ORDER BY s.finished_at ASC, s.id ASC, ws.ordinal ASC ");

        return jdbc.sql(sql.toString()).params(params).query(this::mapSample).list();
    }

    @Override
    public Optional<ExerciseMeta> findExerciseMeta(UUID exerciseId) {
        return jdbc.sql("SELECT id, name, modality FROM training_exercise WHERE id = :id")
                .param("id", exerciseId)
                .query((rs, rowNum) ->
                        new ExerciseMeta(
                                rs.getObject("id", UUID.class),
                                rs.getString("name"),
                                rs.getString("modality")))
                .optional();
    }

    private CompletedSetSample mapSample(ResultSet rs, int rowNum) throws SQLException {
        Instant finishedAt = rs.getObject("finished_at", OffsetDateTime.class).toInstant();
        BigDecimal rawLoad = rs.getObject("load_kg", BigDecimal.class);
        String loadMode = rs.getString("load_mode");
        BigDecimal normalizedLoad = normalizeLoad(rawLoad, loadMode);
        return new CompletedSetSample(
                rs.getObject("session_id", UUID.class),
                rs.getObject("exercise_id", UUID.class),
                rs.getString("exercise_name"),
                rs.getString("modality"),
                finishedAt,
                finishedAt.atOffset(ZoneOffset.UTC).toLocalDate(),
                rs.getObject("reps", Integer.class),
                normalizedLoad,
                rs.getObject("duration_seconds", Integer.class),
                rs.getBoolean("warmup"),
                rs.getBoolean("skipped"));
    }

    private static BigDecimal normalizeLoad(BigDecimal rawLoad, String loadMode) {
        if (rawLoad == null) {
            return null;
        }
        if ("PER_SIDE".equals(loadMode)) {
            return rawLoad.multiply(TWO).setScale(2, RoundingMode.HALF_UP);
        }
        return rawLoad.setScale(2, RoundingMode.HALF_UP);
    }
}
