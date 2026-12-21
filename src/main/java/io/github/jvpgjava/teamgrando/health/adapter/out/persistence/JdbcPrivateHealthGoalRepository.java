package io.github.jvpgjava.teamgrando.health.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.health.application.port.out.PrivateHealthGoalRepository;
import io.github.jvpgjava.teamgrando.health.domain.exception.HealthException;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalKind;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthGoalStatus;
import io.github.jvpgjava.teamgrando.health.domain.model.PrivateHealthGoal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPrivateHealthGoalRepository implements PrivateHealthGoalRepository {

    private final JdbcClient jdbc;

    public JdbcPrivateHealthGoalRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PrivateHealthGoal> findById(UUID id) {
        return jdbc.sql("SELECT * FROM health_goal WHERE id = :id")
                .param("id", id)
                .query(JdbcPrivateHealthGoalRepository::mapRow)
                .optional();
    }

    @Override
    public List<PrivateHealthGoal> findByStudentId(UUID studentId) {
        return jdbc.sql(
                        "SELECT * FROM health_goal WHERE student_id = :studentId ORDER BY"
                                + " created_at DESC")
                .param("studentId", studentId)
                .query(JdbcPrivateHealthGoalRepository::mapRow)
                .list();
    }

    @Override
    public PrivateHealthGoal insert(PrivateHealthGoal g) {
        jdbc.sql(
                        """
                        INSERT INTO health_goal (
                            id, student_id, kind, title, private_target_value, unit,
                            status, start_date, target_date, note, created_at, updated_at, version
                        ) VALUES (
                            :id, :studentId, :kind, :title, :targetVal, :unit,
                            :status, :startDate, :targetDate, :note, :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", g.id())
                .param("studentId", g.studentId())
                .param("kind", g.kind().name())
                .param("title", g.title())
                .param("targetVal", g.privateTargetValue())
                .param("unit", g.unit())
                .param("status", g.status().name())
                .param("startDate", Date.valueOf(g.startDate()))
                .param("targetDate", g.targetDate() != null ? Date.valueOf(g.targetDate()) : null)
                .param("note", g.note())
                .param("createdAt", Timestamp.from(g.createdAt()))
                .param("updatedAt", Timestamp.from(g.updatedAt()))
                .param("version", g.version())
                .update();
        return g;
    }

    @Override
    public PrivateHealthGoal updateCheckingVersion(PrivateHealthGoal g, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE health_goal
                                SET title = :title,
                                    private_target_value = :targetVal,
                                    unit = :unit,
                                    status = :status,
                                    target_date = :targetDate,
                                    note = :note,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("id", g.id())
                        .param("expectedVersion", expectedVersion)
                        .param("title", g.title())
                        .param("targetVal", g.privateTargetValue())
                        .param("unit", g.unit())
                        .param("status", g.status().name())
                        .param(
                                "targetDate",
                                g.targetDate() != null ? Date.valueOf(g.targetDate()) : null)
                        .param("note", g.note())
                        .param("updatedAt", Timestamp.from(g.updatedAt()))
                        .update();
        if (updated == 0) {
            throw new HealthException(
                    ErrorCode.STALE_VERSION,
                    "Versão do objetivo pessoal desatualizada. Recarregue antes de salvar.");
        }
        g.setVersion(expectedVersion + 1);
        return g;
    }

    private static PrivateHealthGoal mapRow(ResultSet rs, int rowNum) throws SQLException {
        Date targetDate = rs.getDate("target_date");
        return new PrivateHealthGoal(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                HealthGoalKind.valueOf(rs.getString("kind")),
                rs.getString("title"),
                rs.getBigDecimal("private_target_value"),
                rs.getString("unit"),
                HealthGoalStatus.valueOf(rs.getString("status")),
                rs.getDate("start_date").toLocalDate(),
                targetDate != null ? targetDate.toLocalDate() : null,
                rs.getString("note"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }
}
