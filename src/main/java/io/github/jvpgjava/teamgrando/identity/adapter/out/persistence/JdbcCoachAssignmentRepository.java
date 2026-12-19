package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.identity.application.port.out.CoachAssignmentRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.CoachAssignment;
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
public class JdbcCoachAssignmentRepository implements CoachAssignmentRepository {

    private final JdbcClient jdbc;

    public JdbcCoachAssignmentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CoachAssignment> findById(UUID id) {
        return jdbc.sql(
                        """
                        SELECT id, coach_id, student_id, valid_from, valid_to, revoked_at, created_by, created_at
                        FROM identity_coach_assignment
                        WHERE id = :id
                        """)
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<CoachAssignment> findActiveByCoachAndStudent(
            UUID coachId, UUID studentId, Instant now) {
        return jdbc.sql(
                        """
                        SELECT id, coach_id, student_id, valid_from, valid_to, revoked_at, created_by, created_at
                        FROM identity_coach_assignment
                        WHERE coach_id = :coachId
                          AND student_id = :studentId
                          AND revoked_at IS NULL
                          AND valid_from <= :now
                          AND (valid_to IS NULL OR valid_to > :now)
                        """)
                .param("coachId", coachId)
                .param("studentId", studentId)
                .param("now", toOffset(now))
                .query(this::mapRow)
                .optional();
    }

    @Override
    public boolean hasActiveAssignment(UUID coachId, UUID studentId, Instant now) {
        return findActiveByCoachAndStudent(coachId, studentId, now).isPresent();
    }

    @Override
    public CoachAssignment save(CoachAssignment assignment) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE identity_coach_assignment
                                SET revoked_at = :revokedAt
                                WHERE id = :id
                                """)
                        .param("revokedAt", toOffset(assignment.revokedAt()))
                        .param("id", assignment.id())
                        .update();

        if (updated == 0) {
            jdbc.sql(
                            """
                            INSERT INTO identity_coach_assignment (
                                id, coach_id, student_id, valid_from, valid_to, revoked_at, created_by, created_at
                            ) VALUES (
                                :id, :coachId, :studentId, :validFrom, :validTo, :revokedAt, :createdBy, :createdAt
                            )
                            """)
                    .param("id", assignment.id())
                    .param("coachId", assignment.coachId())
                    .param("studentId", assignment.studentId())
                    .param("validFrom", toOffset(assignment.validFrom()))
                    .param("validTo", toOffset(assignment.validTo()))
                    .param("revokedAt", toOffset(assignment.revokedAt()))
                    .param("createdBy", assignment.createdBy())
                    .param("createdAt", toOffset(assignment.createdAt()))
                    .update();
        }
        return assignment;
    }

    private CoachAssignment mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime validTo = rs.getObject("valid_to", OffsetDateTime.class);
        OffsetDateTime revokedAt = rs.getObject("revoked_at", OffsetDateTime.class);
        return new CoachAssignment(
                rs.getObject("id", UUID.class),
                rs.getObject("coach_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("valid_from", OffsetDateTime.class).toInstant(),
                validTo != null ? validTo.toInstant() : null,
                revokedAt != null ? revokedAt.toInstant() : null,
                rs.getObject("created_by", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
