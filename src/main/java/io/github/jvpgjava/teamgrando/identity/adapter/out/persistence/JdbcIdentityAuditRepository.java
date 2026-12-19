package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.identity.application.port.out.IdentityAuditRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.IdentityAuditEntry;
import java.time.ZoneOffset;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcIdentityAuditRepository implements IdentityAuditRepository {

    private final JdbcClient jdbc;

    public JdbcIdentityAuditRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void record(IdentityAuditEntry entry) {
        jdbc.sql(
                        """
                        INSERT INTO identity_audit_event (
                            id, actor_account_id, action, target_type, target_id,
                            outcome, reason, trace_id, occurred_at
                        ) VALUES (
                            :id, :actorAccountId, :action, :targetType, :targetId,
                            :outcome, :reason, :traceId, :occurredAt
                        )
                        """)
                .param("id", entry.id())
                .param("actorAccountId", entry.actorAccountId())
                .param("action", entry.action())
                .param("targetType", entry.targetType())
                .param("targetId", entry.targetId())
                .param("outcome", entry.outcome().name())
                .param("reason", entry.reason())
                .param("traceId", entry.traceId())
                .param("occurredAt", entry.occurredAt().atOffset(ZoneOffset.UTC))
                .update();
    }
}
