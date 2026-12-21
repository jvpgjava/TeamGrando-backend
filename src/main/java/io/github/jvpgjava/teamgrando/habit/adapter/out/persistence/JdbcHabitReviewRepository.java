package io.github.jvpgjava.teamgrando.habit.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitReviewRepository;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitReview;
import io.github.jvpgjava.teamgrando.habit.domain.model.ReviewDecision;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcHabitReviewRepository implements HabitReviewRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, checkin_id, reviewer_id, decision, reason, idempotency_key, created_at
            FROM habit_review
            """;

    private final JdbcClient jdbc;

    public JdbcHabitReviewRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<HabitReview> findByCheckinId(UUID checkinId) {
        return jdbc.sql(BASE_SELECT + " WHERE checkin_id = :checkinId ORDER BY created_at DESC")
                .param("checkinId", checkinId)
                .query(this::mapRow)
                .list();
    }

    @Override
    public Optional<HabitReview> findLatestByCheckinId(UUID checkinId) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE checkin_id = :checkinId ORDER BY created_at DESC LIMIT 1")
                .param("checkinId", checkinId)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<HabitReview> findByCheckinAndIdempotencyKey(
            UUID checkinId, UUID idempotencyKey) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE checkin_id = :checkinId AND idempotency_key ="
                                + " :idempotencyKey")
                .param("checkinId", checkinId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public HabitReview insert(HabitReview r) {
        jdbc.sql(
                        """
                        INSERT INTO habit_review (
                            id, checkin_id, reviewer_id, decision, reason, idempotency_key, created_at
                        ) VALUES (
                            :id, :checkinId, :reviewerId, :decision, :reason, :idempotencyKey, :createdAt
                        )
                        """)
                .param("id", r.id())
                .param("checkinId", r.checkinId())
                .param("reviewerId", r.reviewerId())
                .param("decision", r.decision().name())
                .param("reason", r.reason())
                .param("idempotencyKey", r.idempotencyKey())
                .param("createdAt", r.createdAt().atOffset(ZoneOffset.UTC))
                .update();
        return r;
    }

    private HabitReview mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new HabitReview(
                rs.getObject("id", UUID.class),
                rs.getObject("checkin_id", UUID.class),
                rs.getObject("reviewer_id", UUID.class),
                ReviewDecision.valueOf(rs.getString("decision")),
                rs.getString("reason"),
                rs.getObject("idempotency_key", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }
}
