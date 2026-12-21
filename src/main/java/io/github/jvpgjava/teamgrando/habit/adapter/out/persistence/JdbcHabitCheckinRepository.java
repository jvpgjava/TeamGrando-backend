package io.github.jvpgjava.teamgrando.habit.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitCheckinRepository;
import io.github.jvpgjava.teamgrando.habit.domain.model.CheckinStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitCheckin;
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
public class JdbcHabitCheckinRepository implements HabitCheckinRepository {

    private static final String BASE_SELECT =
            """
            SELECT c.id, c.goal_id, c.student_id, c.local_date, c.period_key, c.asset_id,
                   c.asset_sha256, c.duplicate_hash_signal, c.used_accessible_alternative,
                   c.note, c.status, c.idempotency_key, c.submitted_at, c.reviewed_at,
                   c.updated_at, c.version
            FROM habit_checkin c
            """;

    private final JdbcClient jdbc;

    public JdbcHabitCheckinRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<HabitCheckin> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE c.id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<HabitCheckin> findByIdForUpdate(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE c.id = :id FOR UPDATE")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<HabitCheckin> findByStudentAndIdempotencyKey(
            UUID studentId, UUID idempotencyKey) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE c.student_id = :studentId AND c.idempotency_key ="
                                + " :idempotencyKey")
                .param("studentId", studentId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<HabitCheckin> findByGoalAndPeriodKey(UUID goalId, String periodKey) {
        return jdbc.sql(BASE_SELECT + " WHERE c.goal_id = :goalId AND c.period_key = :periodKey")
                .param("goalId", goalId)
                .param("periodKey", periodKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public boolean existsPreviousHashForStudent(UUID studentId, String sha256) {
        Long count =
                jdbc.sql(
                                "SELECT COUNT(*) FROM habit_checkin WHERE student_id = :studentId"
                                        + " AND asset_sha256 = :sha256")
                        .param("studentId", studentId)
                        .param("sha256", sha256)
                        .query(Long.class)
                        .single();
        return count != null && count > 0;
    }

    @Override
    public List<HabitCheckin> findByStudentPage(
            UUID studentId,
            UUID goalId,
            Instant cursorSubmittedAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(BASE_SELECT).append(" WHERE c.student_id = :studentId ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("studentId", studentId);
        if (goalId != null) {
            sql.append(" AND c.goal_id = :goalId ");
            params.put("goalId", goalId);
        }
        if (cursorSubmittedAt != null && cursorId != null) {
            sql.append(
                    " AND (c.submitted_at < :cursorTs OR (c.submitted_at = :cursorTs AND c.id <"
                            + " :cursorId)) ");
            params.put("cursorTs", toOffset(cursorSubmittedAt));
            params.put("cursorId", cursorId);
        }
        sql.append(" ORDER BY c.submitted_at DESC, c.id DESC LIMIT :limit ");
        params.put("limit", limitPlusOne);

        return jdbc.sql(sql.toString()).params(params).query(this::mapRow).list();
    }

    @Override
    public List<HabitCheckin> findReviewQueuePage(
            CheckinStatus status,
            UUID coachFilterId,
            Instant now,
            Instant cursorSubmittedAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE c.status = :status ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("status", status.name());
        if (coachFilterId != null) {
            sql.append(
                    """
                     AND EXISTS (
                         SELECT 1 FROM identity_coach_assignment ca
                         WHERE ca.coach_id = :coachId
                           AND ca.student_id = c.student_id
                           AND ca.revoked_at IS NULL
                           AND ca.valid_from <= :now
                           AND (ca.valid_to IS NULL OR ca.valid_to > :now)
                     )
                    """);
            params.put("coachId", coachFilterId);
            params.put("now", toOffset(now));
        }
        if (cursorSubmittedAt != null && cursorId != null) {
            sql.append(
                    " AND (c.submitted_at > :cursorTs OR (c.submitted_at = :cursorTs AND c.id >"
                            + " :cursorId)) ");
            params.put("cursorTs", toOffset(cursorSubmittedAt));
            params.put("cursorId", cursorId);
        }
        sql.append(" ORDER BY c.submitted_at ASC, c.id ASC LIMIT :limit ");
        params.put("limit", limitPlusOne);

        return jdbc.sql(sql.toString()).params(params).query(this::mapRow).list();
    }

    @Override
    public HabitCheckin insert(HabitCheckin c) {
        jdbc.sql(
                        """
                        INSERT INTO habit_checkin (
                            id, goal_id, student_id, local_date, period_key, asset_id,
                            asset_sha256, duplicate_hash_signal, used_accessible_alternative,
                            note, status, idempotency_key, submitted_at, reviewed_at,
                            updated_at, version
                        ) VALUES (
                            :id, :goalId, :studentId, :localDate, :periodKey, :assetId,
                            :assetSha256, :duplicateHashSignal, :usedAccessibleAlternative,
                            :note, :status, :idempotencyKey, :submittedAt, :reviewedAt,
                            :updatedAt, :version
                        )
                        """)
                .param("id", c.id())
                .param("goalId", c.goalId())
                .param("studentId", c.studentId())
                .param("localDate", c.localDate())
                .param("periodKey", c.periodKey())
                .param("assetId", c.assetId())
                .param("assetSha256", c.assetSha256())
                .param("duplicateHashSignal", c.duplicateHashSignal())
                .param("usedAccessibleAlternative", c.usedAccessibleAlternative())
                .param("note", c.note())
                .param("status", c.status().name())
                .param("idempotencyKey", c.idempotencyKey())
                .param("submittedAt", toOffset(c.submittedAt()))
                .param("reviewedAt", toOffset(c.reviewedAt()))
                .param("updatedAt", toOffset(c.updatedAt()))
                .param("version", c.version())
                .update();
        return c;
    }

    @Override
    public HabitCheckin update(HabitCheckin c) {
        jdbc.sql(
                        """
                        UPDATE habit_checkin
                        SET status = :status,
                            reviewed_at = :reviewedAt,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("status", c.status().name())
                .param("reviewedAt", toOffset(c.reviewedAt()))
                .param("updatedAt", toOffset(c.updatedAt()))
                .param("id", c.id())
                .update();
        c.setVersion(c.version() + 1);
        return c;
    }

    private HabitCheckin mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime reviewedAt = rs.getObject("reviewed_at", OffsetDateTime.class);
        return new HabitCheckin(
                rs.getObject("id", UUID.class),
                rs.getObject("goal_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("local_date", LocalDate.class),
                rs.getString("period_key"),
                rs.getObject("asset_id", UUID.class),
                rs.getString("asset_sha256"),
                rs.getBoolean("duplicate_hash_signal"),
                rs.getBoolean("used_accessible_alternative"),
                rs.getString("note"),
                CheckinStatus.valueOf(rs.getString("status")),
                rs.getObject("idempotency_key", UUID.class),
                rs.getObject("submitted_at", OffsetDateTime.class).toInstant(),
                reviewedAt != null ? reviewedAt.toInstant() : null,
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
