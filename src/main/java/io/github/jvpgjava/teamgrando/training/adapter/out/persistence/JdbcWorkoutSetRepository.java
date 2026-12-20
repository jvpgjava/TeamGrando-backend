package io.github.jvpgjava.teamgrando.training.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutSetRepository;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.LoadMode;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSetRecord;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcWorkoutSetRepository implements WorkoutSetRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, session_id, prescribed_exercise_id, exercise_id, ordinal, reps,
                   load_kg, load_mode, duration_seconds, rpe, warmup, skipped, skip_reason,
                   note, client_id, idempotency_key, deleted_at, created_at, updated_at, version
            FROM training_workout_set
            """;

    private final JdbcClient jdbc;

    public JdbcWorkoutSetRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<WorkoutSetRecord> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<WorkoutSetRecord> findBySessionAndClientId(UUID sessionId, UUID clientId) {
        return jdbc.sql(BASE_SELECT + " WHERE session_id = :sessionId AND client_id = :clientId")
                .param("sessionId", sessionId)
                .param("clientId", clientId)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<WorkoutSetRecord> findBySessionAndIdempotencyKey(
            UUID sessionId, UUID idempotencyKey) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE session_id = :sessionId AND idempotency_key ="
                                + " :idempotencyKey")
                .param("sessionId", sessionId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public boolean existsActiveOrdinal(UUID sessionId, UUID prescribedExerciseId, int ordinal) {
        Long count =
                jdbc.sql(
                                """
                                SELECT COUNT(*)
                                FROM training_workout_set
                                WHERE session_id = :sessionId
                                  AND prescribed_exercise_id = :prescribedExerciseId
                                  AND ordinal = :ordinal
                                  AND deleted_at IS NULL
                                """)
                        .param("sessionId", sessionId)
                        .param("prescribedExerciseId", prescribedExerciseId)
                        .param("ordinal", ordinal)
                        .query(Long.class)
                        .single();
        return count != null && count > 0;
    }

    @Override
    public List<WorkoutSetRecord> findActiveBySessionId(UUID sessionId) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE session_id = :sessionId AND deleted_at IS NULL"
                                + " ORDER BY prescribed_exercise_id ASC, ordinal ASC")
                .param("sessionId", sessionId)
                .query(this::mapRow)
                .list();
    }

    @Override
    public Map<UUID, List<WorkoutSetRecord>> findActiveBySessionIds(Collection<UUID> sessionIds) {
        if (sessionIds == null || sessionIds.isEmpty()) {
            return Map.of();
        }
        List<WorkoutSetRecord> rows =
                jdbc.sql(
                                BASE_SELECT
                                        + " WHERE session_id IN (:sessionIds) AND deleted_at IS"
                                        + " NULL ORDER BY session_id, prescribed_exercise_id ASC,"
                                        + " ordinal ASC")
                        .param("sessionIds", sessionIds)
                        .query(this::mapRow)
                        .list();
        Map<UUID, List<WorkoutSetRecord>> grouped = new LinkedHashMap<>();
        for (WorkoutSetRecord row : rows) {
            grouped.computeIfAbsent(row.sessionId(), ignored -> new ArrayList<>()).add(row);
        }
        return grouped;
    }

    @Override
    public WorkoutSetRecord insert(WorkoutSetRecord set) {
        jdbc.sql(
                        """
                        INSERT INTO training_workout_set (
                            id, session_id, prescribed_exercise_id, exercise_id, ordinal, reps,
                            load_kg, load_mode, duration_seconds, rpe, warmup, skipped,
                            skip_reason, note, client_id, idempotency_key, deleted_at,
                            created_at, updated_at, version
                        ) VALUES (
                            :id, :sessionId, :prescribedExerciseId, :exerciseId, :ordinal, :reps,
                            :loadKg, :loadMode, :durationSeconds, :rpe, :warmup, :skipped,
                            :skipReason, :note, :clientId, :idempotencyKey, :deletedAt,
                            :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", set.id())
                .param("sessionId", set.sessionId())
                .param("prescribedExerciseId", set.prescribedExerciseId())
                .param("exerciseId", set.exerciseId())
                .param("ordinal", set.ordinal())
                .param("reps", set.reps())
                .param("loadKg", set.loadKg())
                .param("loadMode", set.loadMode().name())
                .param("durationSeconds", set.durationSeconds())
                .param("rpe", set.rpe())
                .param("warmup", set.warmup())
                .param("skipped", set.skipped())
                .param("skipReason", set.skipReason())
                .param("note", set.note())
                .param("clientId", set.clientId())
                .param("idempotencyKey", set.idempotencyKey())
                .param("deletedAt", toOffset(set.deletedAt()))
                .param("createdAt", toOffset(set.createdAt()))
                .param("updatedAt", toOffset(set.updatedAt()))
                .param("version", set.version())
                .update();
        return set;
    }

    @Override
    public WorkoutSetRecord updateCheckingVersion(WorkoutSetRecord set, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE training_workout_set
                                SET reps = :reps,
                                    load_kg = :loadKg,
                                    load_mode = :loadMode,
                                    duration_seconds = :durationSeconds,
                                    rpe = :rpe,
                                    warmup = :warmup,
                                    skipped = :skipped,
                                    skip_reason = :skipReason,
                                    note = :note,
                                    deleted_at = :deletedAt,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("reps", set.reps())
                        .param("loadKg", set.loadKg())
                        .param("loadMode", set.loadMode().name())
                        .param("durationSeconds", set.durationSeconds())
                        .param("rpe", set.rpe())
                        .param("warmup", set.warmup())
                        .param("skipped", set.skipped())
                        .param("skipReason", set.skipReason())
                        .param("note", set.note())
                        .param("deletedAt", toOffset(set.deletedAt()))
                        .param("updatedAt", toOffset(set.updatedAt()))
                        .param("id", set.id())
                        .param("expectedVersion", expectedVersion)
                        .update();
        if (updated == 0) {
            throw new TrainingException(
                    ErrorCode.STALE_VERSION,
                    "Versão da série desatualizada. Recarregue antes de salvar.");
        }
        set.setVersion(expectedVersion + 1);
        return set;
    }

    @Override
    public WorkoutSetRecord update(WorkoutSetRecord set) {
        jdbc.sql(
                        """
                        UPDATE training_workout_set
                        SET reps = :reps,
                            load_kg = :loadKg,
                            load_mode = :loadMode,
                            duration_seconds = :durationSeconds,
                            rpe = :rpe,
                            warmup = :warmup,
                            skipped = :skipped,
                            skip_reason = :skipReason,
                            note = :note,
                            deleted_at = :deletedAt,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("reps", set.reps())
                .param("loadKg", set.loadKg())
                .param("loadMode", set.loadMode().name())
                .param("durationSeconds", set.durationSeconds())
                .param("rpe", set.rpe())
                .param("warmup", set.warmup())
                .param("skipped", set.skipped())
                .param("skipReason", set.skipReason())
                .param("note", set.note())
                .param("deletedAt", toOffset(set.deletedAt()))
                .param("updatedAt", toOffset(set.updatedAt()))
                .param("id", set.id())
                .update();
        set.setVersion(set.version() + 1);
        return set;
    }

    private WorkoutSetRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime deletedAt = rs.getObject("deleted_at", OffsetDateTime.class);
        return new WorkoutSetRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("session_id", UUID.class),
                rs.getObject("prescribed_exercise_id", UUID.class),
                rs.getObject("exercise_id", UUID.class),
                rs.getInt("ordinal"),
                rs.getObject("reps", Integer.class),
                rs.getObject("load_kg", BigDecimal.class),
                LoadMode.valueOf(rs.getString("load_mode")),
                rs.getObject("duration_seconds", Integer.class),
                rs.getObject("rpe", BigDecimal.class),
                rs.getBoolean("warmup"),
                rs.getBoolean("skipped"),
                rs.getString("skip_reason"),
                rs.getString("note"),
                rs.getObject("client_id", UUID.class),
                rs.getObject("idempotency_key", UUID.class),
                deletedAt != null ? deletedAt.toInstant() : null,
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
