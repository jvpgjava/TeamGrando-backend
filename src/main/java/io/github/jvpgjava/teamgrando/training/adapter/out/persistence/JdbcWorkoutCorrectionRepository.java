package io.github.jvpgjava.teamgrando.training.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutCorrectionRepository;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutCorrection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcWorkoutCorrectionRepository implements WorkoutCorrectionRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, session_id, actor_account_id, revision, reason,
                   idempotency_key, changes_json, created_at
            FROM training_workout_correction
            """;

    private final JdbcClient jdbc;

    public JdbcWorkoutCorrectionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<WorkoutCorrection> findBySessionId(UUID sessionId) {
        return jdbc.sql(BASE_SELECT + " WHERE session_id = :sessionId ORDER BY revision ASC")
                .param("sessionId", sessionId)
                .query(this::mapRow)
                .list();
    }

    @Override
    public Optional<WorkoutCorrection> findBySessionAndIdempotencyKey(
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
    public WorkoutCorrection insert(WorkoutCorrection correction) {
        jdbc.sql(
                        """
                        INSERT INTO training_workout_correction (
                            id, session_id, actor_account_id, revision, reason,
                            idempotency_key, changes_json, created_at
                        ) VALUES (
                            :id, :sessionId, :actorAccountId, :revision, :reason,
                            :idempotencyKey, :changesJson, :createdAt
                        )
                        """)
                .param("id", correction.id())
                .param("sessionId", correction.sessionId())
                .param("actorAccountId", correction.actorAccountId())
                .param("revision", correction.revision())
                .param("reason", correction.reason())
                .param("idempotencyKey", correction.idempotencyKey())
                .param("changesJson", correction.changesJson())
                .param("createdAt", toOffset(correction.createdAt()))
                .update();
        return correction;
    }

    private WorkoutCorrection mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new WorkoutCorrection(
                rs.getObject("id", UUID.class),
                rs.getObject("session_id", UUID.class),
                rs.getObject("actor_account_id", UUID.class),
                rs.getInt("revision"),
                rs.getString("reason"),
                rs.getObject("idempotency_key", UUID.class),
                rs.getString("changes_json"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
