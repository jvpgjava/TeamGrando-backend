package io.github.jvpgjava.teamgrando.training.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingPlanRepository;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingPlan;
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
public class JdbcTrainingPlanRepository implements TrainingPlanRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, coach_id, title, description, archived, created_at, updated_at, version
            FROM training_plan
            """;

    private final JdbcClient jdbc;

    public JdbcTrainingPlanRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<TrainingPlan> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public List<TrainingPlan> findPage(
            UUID coachId, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne) {
        StringBuilder sql = new StringBuilder(BASE_SELECT).append(" WHERE 1 = 1 ");
        Map<String, Object> params = new LinkedHashMap<>();
        if (coachId != null) {
            sql.append(" AND coach_id = :coachId ");
            params.put("coachId", coachId);
        }
        if (cursorCreatedAt != null && cursorId != null) {
            sql.append(
                    " AND (created_at < :cursorCreatedAt OR (created_at = :cursorCreatedAt AND id"
                            + " < :cursorId)) ");
            params.put("cursorCreatedAt", toOffset(cursorCreatedAt));
            params.put("cursorId", cursorId);
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT :limit ");
        params.put("limit", limitPlusOne);

        return jdbc.sql(sql.toString()).params(params).query(this::mapRow).list();
    }

    @Override
    public TrainingPlan insert(TrainingPlan plan) {
        jdbc.sql(
                        """
                        INSERT INTO training_plan (
                            id, coach_id, title, description, archived, created_at, updated_at, version
                        ) VALUES (
                            :id, :coachId, :title, :description, :archived, :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", plan.id())
                .param("coachId", plan.coachId())
                .param("title", plan.title())
                .param("description", plan.description())
                .param("archived", plan.archived())
                .param("createdAt", toOffset(plan.createdAt()))
                .param("updatedAt", toOffset(plan.updatedAt()))
                .param("version", plan.version())
                .update();
        return plan;
    }

    @Override
    public TrainingPlan update(TrainingPlan plan) {
        jdbc.sql(
                        """
                        UPDATE training_plan
                        SET title = :title,
                            description = :description,
                            archived = :archived,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("title", plan.title())
                .param("description", plan.description())
                .param("archived", plan.archived())
                .param("updatedAt", toOffset(plan.updatedAt()))
                .param("id", plan.id())
                .update();
        plan.setVersion(plan.version() + 1);
        return plan;
    }

    private TrainingPlan mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new TrainingPlan(
                rs.getObject("id", UUID.class),
                rs.getObject("coach_id", UUID.class),
                rs.getString("title"),
                rs.getString("description"),
                rs.getBoolean("archived"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
