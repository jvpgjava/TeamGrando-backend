package io.github.jvpgjava.teamgrando.habit.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitTemplateRepository;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitFrequency;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitTemplate;
import io.github.jvpgjava.teamgrando.habit.domain.model.ProofPolicy;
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
public class JdbcHabitTemplateRepository implements HabitTemplateRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, code, title, description, frequency, proof_policy, accessible_alternative,
                   auto_approve, active, created_by, created_at, updated_at
            FROM habit_template
            """;

    private final JdbcClient jdbc;

    public JdbcHabitTemplateRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<HabitTemplate> findActive() {
        return jdbc.sql(BASE_SELECT + " WHERE active = TRUE ORDER BY title ASC")
                .query(this::mapRow)
                .list();
    }

    @Override
    public Optional<HabitTemplate> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public boolean existsByCode(String code) {
        Long count =
                jdbc.sql("SELECT COUNT(*) FROM habit_template WHERE code = :code")
                        .param("code", code)
                        .query(Long.class)
                        .single();
        return count != null && count > 0;
    }

    @Override
    public HabitTemplate insert(HabitTemplate t) {
        jdbc.sql(
                        """
                        INSERT INTO habit_template (
                            id, code, title, description, frequency, proof_policy,
                            accessible_alternative, auto_approve, active, created_by,
                            created_at, updated_at
                        ) VALUES (
                            :id, :code, :title, :description, :frequency, :proofPolicy,
                            :accessibleAlternative, :autoApprove, :active, :createdBy,
                            :createdAt, :updatedAt
                        )
                        """)
                .param("id", t.id())
                .param("code", t.code())
                .param("title", t.title())
                .param("description", t.description())
                .param("frequency", t.frequency().name())
                .param("proofPolicy", t.proofPolicy().name())
                .param("accessibleAlternative", t.accessibleAlternative())
                .param("autoApprove", t.autoApprove())
                .param("active", t.active())
                .param("createdBy", t.createdBy())
                .param("createdAt", t.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", t.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
        return t;
    }

    private HabitTemplate mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new HabitTemplate(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("title"),
                rs.getString("description"),
                HabitFrequency.valueOf(rs.getString("frequency")),
                ProofPolicy.valueOf(rs.getString("proof_policy")),
                rs.getString("accessible_alternative"),
                rs.getBoolean("auto_approve"),
                rs.getBoolean("active"),
                rs.getObject("created_by", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
