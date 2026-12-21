package io.github.jvpgjava.teamgrando.habit.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.habit.application.port.out.HabitGoalRepository;
import io.github.jvpgjava.teamgrando.habit.domain.exception.HabitException;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitFrequency;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoal;
import io.github.jvpgjava.teamgrando.habit.domain.model.HabitGoalStatus;
import io.github.jvpgjava.teamgrando.habit.domain.model.ProofPolicy;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcHabitGoalRepository implements HabitGoalRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, student_id, template_id, title, frequency, timezone, proof_policy,
                   status, start_date, end_date, created_at, updated_at, version
            FROM habit_goal
            """;

    private final JdbcClient jdbc;

    public JdbcHabitGoalRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<HabitGoal> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public List<HabitGoal> findByStudentId(UUID studentId) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE student_id = :studentId ORDER BY created_at DESC, id"
                                + " DESC")
                .param("studentId", studentId)
                .query(this::mapRow)
                .list();
    }

    @Override
    public HabitGoal insert(HabitGoal g) {
        jdbc.sql(
                        """
                        INSERT INTO habit_goal (
                            id, student_id, template_id, title, frequency, timezone, proof_policy,
                            status, start_date, end_date, created_at, updated_at, version
                        ) VALUES (
                            :id, :studentId, :templateId, :title, :frequency, :timezone, :proofPolicy,
                            :status, :startDate, :endDate, :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", g.id())
                .param("studentId", g.studentId())
                .param("templateId", g.templateId())
                .param("title", g.title())
                .param("frequency", g.frequency().name())
                .param("timezone", g.timezone())
                .param("proofPolicy", g.proofPolicy().name())
                .param("status", g.status().name())
                .param("startDate", g.startDate())
                .param("endDate", g.endDate())
                .param("createdAt", g.createdAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", g.updatedAt().atOffset(ZoneOffset.UTC))
                .param("version", g.version())
                .update();
        return g;
    }

    @Override
    public HabitGoal updateCheckingVersion(HabitGoal g, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE habit_goal
                                SET title = :title,
                                    timezone = :timezone,
                                    status = :status,
                                    end_date = :endDate,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("title", g.title())
                        .param("timezone", g.timezone())
                        .param("status", g.status().name())
                        .param("endDate", g.endDate())
                        .param("updatedAt", g.updatedAt().atOffset(ZoneOffset.UTC))
                        .param("id", g.id())
                        .param("expectedVersion", expectedVersion)
                        .update();
        if (updated == 0) {
            throw new HabitException(
                    ErrorCode.STALE_VERSION,
                    "Versão do hábito desatualizada. Recarregue antes de salvar.");
        }
        g.setVersion(expectedVersion + 1);
        return g;
    }

    private HabitGoal mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new HabitGoal(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("template_id", UUID.class),
                rs.getString("title"),
                HabitFrequency.valueOf(rs.getString("frequency")),
                rs.getString("timezone"),
                ProofPolicy.valueOf(rs.getString("proof_policy")),
                HabitGoalStatus.valueOf(rs.getString("status")),
                rs.getObject("start_date", LocalDate.class),
                rs.getObject("end_date", LocalDate.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }
}
