package io.github.jvpgjava.teamgrando.habit.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitAppealRepository;
import io.github.jvpgjava.teamgrando.habit.domain.model.AppealStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitAppeal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcHabitAppealRepository implements HabitAppealRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, checkin_id, review_id, student_id, reason, status, resolution_reason,
                   resolved_by, open_idempotency_key, resolve_idempotency_key,
                   created_at, resolved_at
            FROM habit_appeal
            """;

    private final JdbcClient jdbc;

    public JdbcHabitAppealRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<HabitAppeal> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<HabitAppeal> findByCheckinAndOpenIdempotencyKey(
            UUID checkinId, UUID idempotencyKey) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE checkin_id = :checkinId AND open_idempotency_key ="
                                + " :idempotencyKey")
                .param("checkinId", checkinId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public boolean existsOpenAppealForCheckin(UUID checkinId) {
        Long count =
                jdbc.sql(
                                "SELECT COUNT(*) FROM habit_appeal WHERE checkin_id = :checkinId"
                                        + " AND status = 'OPEN'")
                        .param("checkinId", checkinId)
                        .query(Long.class)
                        .single();
        return count != null && count > 0;
    }

    @Override
    public HabitAppeal insert(HabitAppeal a) {
        jdbc.sql(
                        """
                        INSERT INTO habit_appeal (
                            id, checkin_id, review_id, student_id, reason, status,
                            resolution_reason, resolved_by, open_idempotency_key,
                            resolve_idempotency_key, created_at, resolved_at
                        ) VALUES (
                            :id, :checkinId, :reviewId, :studentId, :reason, :status,
                            :resolutionReason, :resolvedBy, :openIdempotencyKey,
                            :resolveIdempotencyKey, :createdAt, :resolvedAt
                        )
                        """)
                .param("id", a.id())
                .param("checkinId", a.checkinId())
                .param("reviewId", a.reviewId())
                .param("studentId", a.studentId())
                .param("reason", a.reason())
                .param("status", a.status().name())
                .param("resolutionReason", a.resolutionReason())
                .param("resolvedBy", a.resolvedBy())
                .param("openIdempotencyKey", a.openIdempotencyKey())
                .param("resolveIdempotencyKey", a.resolveIdempotencyKey())
                .param("createdAt", toOffset(a.createdAt()))
                .param("resolvedAt", toOffset(a.resolvedAt()))
                .update();
        return a;
    }

    @Override
    public HabitAppeal update(HabitAppeal a) {
        jdbc.sql(
                        """
                        UPDATE habit_appeal
                        SET status = :status,
                            resolution_reason = :resolutionReason,
                            resolved_by = :resolvedBy,
                            resolve_idempotency_key = :resolveIdempotencyKey,
                            resolved_at = :resolvedAt
                        WHERE id = :id
                        """)
                .param("status", a.status().name())
                .param("resolutionReason", a.resolutionReason())
                .param("resolvedBy", a.resolvedBy())
                .param("resolveIdempotencyKey", a.resolveIdempotencyKey())
                .param("resolvedAt", toOffset(a.resolvedAt()))
                .param("id", a.id())
                .update();
        return a;
    }

    private HabitAppeal mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime resolvedAt = rs.getObject("resolved_at", OffsetDateTime.class);
        return new HabitAppeal(
                rs.getObject("id", UUID.class),
                rs.getObject("checkin_id", UUID.class),
                rs.getObject("review_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getString("reason"),
                AppealStatus.valueOf(rs.getString("status")),
                rs.getString("resolution_reason"),
                rs.getObject("resolved_by", UUID.class),
                rs.getObject("open_idempotency_key", UUID.class),
                rs.getObject("resolve_idempotency_key", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                resolvedAt != null ? resolvedAt.toInstant() : null);
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
