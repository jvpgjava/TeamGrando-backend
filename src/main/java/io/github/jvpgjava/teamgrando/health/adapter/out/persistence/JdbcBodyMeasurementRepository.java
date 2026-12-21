package io.github.jvpgjava.teamgrando.health.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.health.application.port.out.BodyMeasurementRepository;
import io.github.jvpgjava.teamgrando.health.domain.exception.HealthException;
import io.github.jvpgjava.teamgrando.health.domain.model.BodyMeasurement;
import io.github.jvpgjava.teamgrando.health.domain.model.HealthShareableField;
import io.github.jvpgjava.teamgrando.health.domain.model.MeasurementSource;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcBodyMeasurementRepository implements BodyMeasurementRepository {

    private final JdbcClient jdbc;

    public JdbcBodyMeasurementRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<BodyMeasurement> findActiveById(UUID id) {
        return jdbc.sql("SELECT * FROM health_measurement WHERE id = :id AND deleted_at IS NULL")
                .param("id", id)
                .query(JdbcBodyMeasurementRepository::mapRow)
                .optional();
    }

    @Override
    public List<BodyMeasurement> findActiveByStudentPage(
            UUID studentId,
            LocalDate fromDate,
            LocalDate toDate,
            Instant cursorTakenAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT * FROM health_measurement
                        WHERE student_id = :studentId AND deleted_at IS NULL
                        """);
        if (fromDate != null) {
            sql.append(" AND local_date >= :fromDate");
        }
        if (toDate != null) {
            sql.append(" AND local_date <= :toDate");
        }
        if (cursorTakenAt != null && cursorId != null) {
            sql.append(" AND (taken_at < :cursorTs OR (taken_at = :cursorTs AND id < :cursorId))");
        }
        sql.append(" ORDER BY taken_at DESC, id DESC LIMIT :limit");

        JdbcClient.StatementSpec spec =
                jdbc.sql(sql.toString()).param("studentId", studentId).param("limit", limitPlusOne);
        if (fromDate != null) {
            spec = spec.param("fromDate", Date.valueOf(fromDate));
        }
        if (toDate != null) {
            spec = spec.param("toDate", Date.valueOf(toDate));
        }
        if (cursorTakenAt != null && cursorId != null) {
            spec =
                    spec.param("cursorTs", Timestamp.from(cursorTakenAt))
                            .param("cursorId", cursorId);
        }
        return spec.query(JdbcBodyMeasurementRepository::mapRow).list();
    }

    @Override
    public List<BodyMeasurement> findActiveByStudentDateRange(
            UUID studentId, LocalDate fromDate, LocalDate toDate) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT * FROM health_measurement
                        WHERE student_id = :studentId AND deleted_at IS NULL
                        """);
        if (fromDate != null) {
            sql.append(" AND local_date >= :fromDate");
        }
        if (toDate != null) {
            sql.append(" AND local_date <= :toDate");
        }
        sql.append(" ORDER BY taken_at ASC, id ASC");

        JdbcClient.StatementSpec spec = jdbc.sql(sql.toString()).param("studentId", studentId);
        if (fromDate != null) {
            spec = spec.param("fromDate", Date.valueOf(fromDate));
        }
        if (toDate != null) {
            spec = spec.param("toDate", Date.valueOf(toDate));
        }
        return spec.query(JdbcBodyMeasurementRepository::mapRow).list();
    }

    @Override
    public Optional<BodyMeasurement> findLatestActiveByStudent(UUID studentId) {
        return jdbc.sql(
                        """
                        SELECT * FROM health_measurement
                        WHERE student_id = :studentId AND deleted_at IS NULL
                        ORDER BY taken_at DESC, id DESC
                        LIMIT 1
                        """)
                .param("studentId", studentId)
                .query(JdbcBodyMeasurementRepository::mapRow)
                .optional();
    }

    @Override
    public BodyMeasurement insert(BodyMeasurement m) {
        jdbc.sql(
                        """
                        INSERT INTO health_measurement (
                            id, student_id, taken_at, local_date, timezone,
                            weight_kg, height_cm, body_fat_pct, lean_mass_kg, waist_cm,
                            method, source, shared_fields, note, deleted_at,
                            created_at, updated_at, version
                        ) VALUES (
                            :id, :studentId, :takenAt, :localDate, :timezone,
                            :weightKg, :heightCm, :bodyFatPct, :leanMassKg, :waistCm,
                            :method, :source, :sharedFields, :note, :deletedAt,
                            :createdAt, :updatedAt, :version
                        )
                        """)
                .param("id", m.id())
                .param("studentId", m.studentId())
                .param("takenAt", Timestamp.from(m.takenAt()))
                .param("localDate", Date.valueOf(m.localDate()))
                .param("timezone", m.timezone())
                .param("weightKg", m.weightKg())
                .param("heightCm", m.heightCm())
                .param("bodyFatPct", m.bodyFatPct())
                .param("leanMassKg", m.leanMassKg())
                .param("waistCm", m.waistCm())
                .param("method", m.method())
                .param("source", m.source().name())
                .param("sharedFields", HealthShareableField.toCsv(m.sharedFields()))
                .param("note", m.note())
                .param("deletedAt", m.deletedAt() != null ? Timestamp.from(m.deletedAt()) : null)
                .param("createdAt", Timestamp.from(m.createdAt()))
                .param("updatedAt", Timestamp.from(m.updatedAt()))
                .param("version", m.version())
                .update();
        return m;
    }

    @Override
    public BodyMeasurement updateCheckingVersion(BodyMeasurement m, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE health_measurement
                                SET taken_at = :takenAt,
                                    local_date = :localDate,
                                    weight_kg = :weightKg,
                                    height_cm = :heightCm,
                                    body_fat_pct = :bodyFatPct,
                                    lean_mass_kg = :leanMassKg,
                                    waist_cm = :waistCm,
                                    method = :method,
                                    source = :source,
                                    shared_fields = :sharedFields,
                                    note = :note,
                                    deleted_at = :deletedAt,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("id", m.id())
                        .param("expectedVersion", expectedVersion)
                        .param("takenAt", Timestamp.from(m.takenAt()))
                        .param("localDate", Date.valueOf(m.localDate()))
                        .param("weightKg", m.weightKg())
                        .param("heightCm", m.heightCm())
                        .param("bodyFatPct", m.bodyFatPct())
                        .param("leanMassKg", m.leanMassKg())
                        .param("waistCm", m.waistCm())
                        .param("method", m.method())
                        .param("source", m.source().name())
                        .param("sharedFields", HealthShareableField.toCsv(m.sharedFields()))
                        .param("note", m.note())
                        .param(
                                "deletedAt",
                                m.deletedAt() != null ? Timestamp.from(m.deletedAt()) : null)
                        .param("updatedAt", Timestamp.from(m.updatedAt()))
                        .update();
        if (updated == 0) {
            throw new HealthException(
                    ErrorCode.STALE_VERSION,
                    "Versão do registro de medida desatualizada. Recarregue antes de salvar.");
        }
        m.setVersion(expectedVersion + 1);
        return m;
    }

    private static BodyMeasurement mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp deletedAt = rs.getTimestamp("deleted_at");
        return new BodyMeasurement(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getTimestamp("taken_at").toInstant(),
                rs.getDate("local_date").toLocalDate(),
                rs.getString("timezone"),
                rs.getBigDecimal("weight_kg"),
                rs.getBigDecimal("height_cm"),
                rs.getBigDecimal("body_fat_pct"),
                rs.getBigDecimal("lean_mass_kg"),
                rs.getBigDecimal("waist_cm"),
                rs.getString("method"),
                MeasurementSource.valueOf(rs.getString("source")),
                HealthShareableField.fromCsv(rs.getString("shared_fields")),
                rs.getString("note"),
                deletedAt != null ? deletedAt.toInstant() : null,
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }
}
