package io.github.jvpgjava.teamgrando.training.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.training.application.port.out.WorkoutSessionRepository;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSession;
import io.github.jvpgjava.teamgrando.training.domain.model.WorkoutSessionStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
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
public class JdbcWorkoutSessionRepository implements WorkoutSessionRepository {

    private static final String BASE_SELECT =
            """
            SELECT s.id, s.student_id, s.assignment_id, s.plan_version_id, s.plan_day_id,
                   s.status, s.started_at, s.finished_at, s.client_id,
                   s.start_idempotency_key, s.close_idempotency_key, s.cancel_reason,
                   s.notes, s.revision, s.created_at, s.updated_at, s.version
            FROM training_workout_session s
            """;

    private final JdbcClient jdbc;

    public JdbcWorkoutSessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<WorkoutSession> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE s.id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<WorkoutSession> findByIdForUpdate(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE s.id = :id FOR UPDATE")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<WorkoutSession> findByStudentAndClientId(UUID studentId, UUID clientId) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE s.student_id = :studentId AND s.client_id = :clientId")
                .param("studentId", studentId)
                .param("clientId", clientId)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<WorkoutSession> findByStudentAndStartIdempotencyKey(
            UUID studentId, UUID idempotencyKey) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE s.student_id = :studentId AND s.start_idempotency_key ="
                                + " :idempotencyKey")
                .param("studentId", studentId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public List<WorkoutSession> findPage(
            UUID studentId,
            WorkoutSessionStatus status,
            boolean excludeCanceled,
            Instant from,
            Instant to,
            UUID exerciseId,
            Instant cursorStartedAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(BASE_SELECT).append(" WHERE s.student_id = :studentId ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("studentId", studentId);
        if (status != null) {
            sql.append(" AND s.status = :status ");
            params.put("status", status.name());
        } else if (excludeCanceled) {
            sql.append(" AND s.status <> 'CANCELED' ");
        }
        if (from != null) {
            sql.append(" AND s.started_at >= :from ");
            params.put("from", toOffset(from));
        }
        if (to != null) {
            sql.append(" AND s.started_at <= :to ");
            params.put("to", toOffset(to));
        }
        if (exerciseId != null) {
            sql.append(
                    " AND EXISTS (SELECT 1 FROM training_workout_set ws WHERE ws.session_id = s.id"
                            + " AND ws.exercise_id = :exerciseId AND ws.deleted_at IS NULL) ");
            params.put("exerciseId", exerciseId);
        }
        if (cursorStartedAt != null && cursorId != null) {
            sql.append(
                    " AND (s.started_at < :cursorStartedAt OR (s.started_at = :cursorStartedAt AND"
                            + " s.id < :cursorId)) ");
            params.put("cursorStartedAt", toOffset(cursorStartedAt));
            params.put("cursorId", cursorId);
        }
        sql.append(" ORDER BY s.started_at DESC, s.id DESC LIMIT :limit ");
        params.put("limit", limitPlusOne);

        return jdbc.sql(sql.toString()).params(params).query(this::mapRow).list();
    }

    @Override
    public WorkoutSession insert(WorkoutSession session) {
        jdbc.sql(
                        """
                        INSERT INTO training_workout_session (
                            id, student_id, assignment_id, plan_version_id, plan_day_id, status,
                            started_at, finished_at, client_id, start_idempotency_key,
                            close_idempotency_key, cancel_reason, notes, revision, created_at,
                            updated_at, version
                        ) VALUES (
                            :id, :studentId, :assignmentId, :planVersionId, :planDayId, :status,
                            :startedAt, :finishedAt, :clientId, :startIdempotencyKey,
                            :closeIdempotencyKey, :cancelReason, :notes, :revision, :createdAt,
                            :updatedAt, :version
                        )
                        """)
                .param("id", session.id())
                .param("studentId", session.studentId())
                .param("assignmentId", session.assignmentId())
                .param("planVersionId", session.planVersionId())
                .param("planDayId", session.planDayId())
                .param("status", session.status().name())
                .param("startedAt", toOffset(session.startedAt()))
                .param("finishedAt", toOffset(session.finishedAt()))
                .param("clientId", session.clientId())
                .param("startIdempotencyKey", session.startIdempotencyKey())
                .param("closeIdempotencyKey", session.closeIdempotencyKey())
                .param("cancelReason", session.cancelReason())
                .param("notes", session.notes())
                .param("revision", session.revision())
                .param("createdAt", toOffset(session.createdAt()))
                .param("updatedAt", toOffset(session.updatedAt()))
                .param("version", session.version())
                .update();
        return session;
    }

    @Override
    public WorkoutSession update(WorkoutSession session) {
        jdbc.sql(
                        """
                        UPDATE training_workout_session
                        SET status = :status,
                            finished_at = :finishedAt,
                            close_idempotency_key = :closeIdempotencyKey,
                            cancel_reason = :cancelReason,
                            notes = :notes,
                            revision = :revision,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("status", session.status().name())
                .param("finishedAt", toOffset(session.finishedAt()))
                .param("closeIdempotencyKey", session.closeIdempotencyKey())
                .param("cancelReason", session.cancelReason())
                .param("notes", session.notes())
                .param("revision", session.revision())
                .param("updatedAt", toOffset(session.updatedAt()))
                .param("id", session.id())
                .update();
        session.setVersion(session.version() + 1);
        return session;
    }

    private WorkoutSession mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime finishedAt = rs.getObject("finished_at", OffsetDateTime.class);
        return new WorkoutSession(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("assignment_id", UUID.class),
                rs.getObject("plan_version_id", UUID.class),
                rs.getObject("plan_day_id", UUID.class),
                WorkoutSessionStatus.valueOf(rs.getString("status")),
                rs.getObject("started_at", OffsetDateTime.class).toInstant(),
                finishedAt != null ? finishedAt.toInstant() : null,
                rs.getObject("client_id", UUID.class),
                rs.getObject("start_idempotency_key", UUID.class),
                rs.getObject("close_idempotency_key", UUID.class),
                rs.getString("cancel_reason"),
                rs.getString("notes"),
                rs.getInt("revision"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
