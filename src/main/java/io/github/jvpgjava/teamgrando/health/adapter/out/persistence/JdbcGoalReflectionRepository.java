package io.github.jvpgjava.teamgrando.health.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.health.application.port.out.GoalReflectionRepository;
import io.github.jvpgjava.teamgrando.health.domain.model.GoalReflection;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGoalReflectionRepository implements GoalReflectionRepository {

    private final JdbcClient jdbc;

    public JdbcGoalReflectionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<GoalReflection> findByGoalAndIdempotencyKey(UUID goalId, UUID idempotencyKey) {
        return jdbc.sql(
                        """
                        SELECT * FROM health_goal_reflection
                        WHERE goal_id = :goalId AND idempotency_key = :idemKey
                        """)
                .param("goalId", goalId)
                .param("idemKey", idempotencyKey)
                .query(JdbcGoalReflectionRepository::mapRow)
                .optional();
    }

    @Override
    public Map<UUID, ReflectionStats> summarizeByStudent(UUID studentId) {
        Map<UUID, ReflectionStats> map = new HashMap<>();
        jdbc.sql(
                        """
                        SELECT goal_id, COUNT(*) AS cnt, MAX(reflection_date) AS last_date
                        FROM health_goal_reflection
                        WHERE student_id = :studentId
                        GROUP BY goal_id
                        """)
                .param("studentId", studentId)
                .query(rs -> {
                    UUID goalId = rs.getObject("goal_id", UUID.class);
                    long cnt = rs.getLong("cnt");
                    Date lastDate = rs.getDate("last_date");
                    map.put(
                            goalId,
                            new ReflectionStats(
                                    cnt, lastDate != null ? lastDate.toLocalDate() : null));
                });
        return map;
    }

    @Override
    public GoalReflection insert(GoalReflection r) {
        jdbc.sql(
                        """
                        INSERT INTO health_goal_reflection (
                            id, goal_id, student_id, reflection_date, note, mood_tag,
                            request_neutral_credit, idempotency_key, created_at
                        ) VALUES (
                            :id, :goalId, :studentId, :reflectionDate, :note, :moodTag,
                            :requestNeutralCredit, :idemKey, :createdAt
                        )
                        """)
                .param("id", r.id())
                .param("goalId", r.goalId())
                .param("studentId", r.studentId())
                .param("reflectionDate", Date.valueOf(r.reflectionDate()))
                .param("note", r.note())
                .param("moodTag", r.moodTag())
                .param("requestNeutralCredit", r.requestNeutralCredit())
                .param("idemKey", r.idempotencyKey())
                .param("createdAt", Timestamp.from(r.createdAt()))
                .update();
        return r;
    }

    private static GoalReflection mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new GoalReflection(
                rs.getObject("id", UUID.class),
                rs.getObject("goal_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getDate("reflection_date").toLocalDate(),
                rs.getString("note"),
                rs.getString("mood_tag"),
                rs.getBoolean("request_neutral_credit"),
                rs.getObject("idempotency_key", UUID.class),
                rs.getTimestamp("created_at").toInstant());
    }
}
