package io.github.jvpgjava.teamgrando.training.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.training.application.port.out.TrainingAssignmentRepository;
import io.github.jvpgjava.teamgrando.training.domain.exception.TrainingException;
import io.github.jvpgjava.teamgrando.training.domain.model.AssignmentStatus;
import io.github.jvpgjava.teamgrando.training.domain.model.TrainingAssignment;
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
public class JdbcTrainingAssignmentRepository implements TrainingAssignmentRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, student_id, coach_id, plan_version_id, status, valid_from, valid_to,
                   notes, idempotency_key, created_at, updated_at, version
            FROM training_plan_assignment
            """;

    private final JdbcClient jdbc;

    public JdbcTrainingAssignmentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<TrainingAssignment> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<TrainingAssignment> findByCoachAndIdempotencyKey(
            UUID coachId, UUID idempotencyKey) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE coach_id = :coachId AND idempotency_key ="
                                + " :idempotencyKey")
                .param("coachId", coachId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public List<TrainingAssignment> findActiveByStudentId(UUID studentId) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE student_id = :studentId AND status = 'ACTIVE' ORDER BY"
                                + " valid_from DESC, id DESC")
                .param("studentId", studentId)
                .query(this::mapRow)
                .list();
    }

    @Override
    public List<TrainingAssignment> findByStudentPage(
            UUID studentId,
            boolean activeOnly,
            Instant cursorCreatedAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(BASE_SELECT).append(" WHERE student_id = :studentId ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("studentId", studentId);
        if (activeOnly) {
            sql.append(" AND status = 'ACTIVE' ");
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
    public TrainingAssignment insert(TrainingAssignment assignment) {
        jdbc.sql(
                        """
                        INSERT INTO training_plan_assignment (
                            id, student_id, coach_id, plan_version_id, status, valid_from, valid_to,
                            notes, idempotency_key, created_at, updated_at, version
                        ) VALUES (
                            :id, :studentId, :coachId, :planVersionId, :status, :validFrom, :validTo,
                            :notes, :idempotencyKey, :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", assignment.id())
                .param("studentId", assignment.studentId())
                .param("coachId", assignment.coachId())
                .param("planVersionId", assignment.planVersionId())
                .param("status", assignment.status().name())
                .param("validFrom", assignment.validFrom())
                .param("validTo", assignment.validTo())
                .param("notes", assignment.notes())
                .param("idempotencyKey", assignment.idempotencyKey())
                .param("createdAt", toOffset(assignment.createdAt()))
                .param("updatedAt", toOffset(assignment.updatedAt()))
                .param("version", assignment.version())
                .update();
        return assignment;
    }

    @Override
    public TrainingAssignment update(TrainingAssignment assignment) {
        jdbc.sql(
                        """
                        UPDATE training_plan_assignment
                        SET status = :status,
                            valid_from = :validFrom,
                            valid_to = :validTo,
                            notes = :notes,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("status", assignment.status().name())
                .param("validFrom", assignment.validFrom())
                .param("validTo", assignment.validTo())
                .param("notes", assignment.notes())
                .param("updatedAt", toOffset(assignment.updatedAt()))
                .param("id", assignment.id())
                .update();
        assignment.setVersion(assignment.version() + 1);
        return assignment;
    }

    @Override
    public TrainingAssignment updateCheckingVersion(
            TrainingAssignment assignment, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE training_plan_assignment
                                SET status = :status,
                                    valid_from = :validFrom,
                                    valid_to = :validTo,
                                    notes = :notes,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("status", assignment.status().name())
                        .param("validFrom", assignment.validFrom())
                        .param("validTo", assignment.validTo())
                        .param("notes", assignment.notes())
                        .param("updatedAt", toOffset(assignment.updatedAt()))
                        .param("id", assignment.id())
                        .param("expectedVersion", expectedVersion)
                        .update();
        if (updated == 0) {
            throw new TrainingException(
                    ErrorCode.STALE_VERSION,
                    "Versão da atribuição desatualizada. Recarregue antes de salvar.");
        }
        assignment.setVersion(expectedVersion + 1);
        return assignment;
    }

    private TrainingAssignment mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new TrainingAssignment(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("coach_id", UUID.class),
                rs.getObject("plan_version_id", UUID.class),
                AssignmentStatus.valueOf(rs.getString("status")),
                rs.getObject("valid_from", LocalDate.class),
                rs.getObject("valid_to", LocalDate.class),
                rs.getString("notes"),
                rs.getObject("idempotency_key", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
