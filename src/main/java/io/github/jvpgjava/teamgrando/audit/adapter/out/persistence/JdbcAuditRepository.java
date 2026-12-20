package io.github.jvpgjava.teamgrando.audit.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.audit.application.port.out.AuditRepository;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditOutcome;
import io.github.jvpgjava.teamgrando.audit.domain.model.AuditRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAuditRepository implements AuditRepository {

    private final JdbcClient jdbc;

    public JdbcAuditRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void append(AuditRecord record) {
        jdbc.sql(
                        """
                        INSERT INTO audit_entry (
                            id, actor_account_id, action, target_type, target_id,
                            outcome, reason, trace_id, occurred_at
                        ) VALUES (
                            :id, :actorAccountId, :action, :targetType, :targetId,
                            :outcome, :reason, :traceId, :occurredAt
                        )
                        """)
                .param("id", record.id())
                .param("actorAccountId", record.actorAccountId())
                .param("action", record.action())
                .param("targetType", record.targetType())
                .param("targetId", record.targetId())
                .param("outcome", record.outcome().name())
                .param("reason", record.reason())
                .param("traceId", record.traceId())
                .param("occurredAt", record.occurredAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    @Override
    public List<AuditRecord> findPage(
            UUID actorId,
            String action,
            Instant from,
            Instant to,
            Instant cursorOccurredAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT id, actor_account_id, action, target_type, target_id,
                               outcome, reason, trace_id, occurred_at
                        FROM audit_entry
                        WHERE 1 = 1
                        """);
        Map<String, Object> params = new LinkedHashMap<>();
        if (actorId != null) {
            sql.append(" AND actor_account_id = :actorId");
            params.put("actorId", actorId);
        }
        if (action != null) {
            sql.append(" AND action = :action");
            params.put("action", action);
        }
        if (from != null) {
            sql.append(" AND occurred_at >= :from");
            params.put("from", from.atOffset(ZoneOffset.UTC));
        }
        if (to != null) {
            sql.append(" AND occurred_at <= :to");
            params.put("to", to.atOffset(ZoneOffset.UTC));
        }
        if (cursorOccurredAt != null && cursorId != null) {
            sql.append(
                    " AND (occurred_at < :cursorOccurredAt OR (occurred_at = :cursorOccurredAt AND"
                            + " id < :cursorId))");
            params.put("cursorOccurredAt", cursorOccurredAt.atOffset(ZoneOffset.UTC));
            params.put("cursorId", cursorId);
        }
        sql.append(" ORDER BY occurred_at DESC, id DESC LIMIT :limit");
        params.put("limit", limitPlusOne);

        JdbcClient.StatementSpec spec = jdbc.sql(sql.toString());
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            spec = spec.param(entry.getKey(), entry.getValue());
        }
        return spec.query(this::mapRow).list();
    }

    private AuditRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new AuditRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_account_id", UUID.class),
                rs.getString("action"),
                rs.getString("target_type"),
                rs.getString("target_id"),
                AuditOutcome.valueOf(rs.getString("outcome")),
                rs.getString("reason"),
                rs.getString("trace_id"),
                rs.getObject("occurred_at", OffsetDateTime.class).toInstant());
    }
}
