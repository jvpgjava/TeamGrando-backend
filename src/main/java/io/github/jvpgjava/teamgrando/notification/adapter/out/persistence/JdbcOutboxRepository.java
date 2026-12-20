package io.github.jvpgjava.teamgrando.notification.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.notification.application.port.out.OutboxRepository;
import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxMessage;
import io.github.jvpgjava.teamgrando.notification.domain.model.OutboxStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcOutboxRepository implements OutboxRepository {

    private final JdbcClient jdbc;

    public JdbcOutboxRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(OutboxMessage message) {
        jdbc.sql(
                        """
                        INSERT INTO infra_outbox (
                            event_id, event_type, schema_version, aggregate_id, trace_id,
                            payload_json, status, attempts, max_attempts, available_at,
                            lease_owner, lease_expires_at, last_error, created_at, processed_at
                        ) VALUES (
                            :eventId, :eventType, :schemaVersion, :aggregateId, :traceId,
                            :payloadJson, :status, :attempts, :maxAttempts, :availableAt,
                            :leaseOwner, :leaseExpiresAt, :lastError, :createdAt, :processedAt
                        )
                        """)
                .param("eventId", message.eventId())
                .param("eventType", message.eventType())
                .param("schemaVersion", message.schemaVersion())
                .param("aggregateId", message.aggregateId())
                .param("traceId", message.traceId())
                .param("payloadJson", message.payloadJson())
                .param("status", message.status().name())
                .param("attempts", message.attempts())
                .param("maxAttempts", message.maxAttempts())
                .param("availableAt", toOffset(message.availableAt()))
                .param("leaseOwner", message.leaseOwner())
                .param("leaseExpiresAt", toOffset(message.leaseExpiresAt()))
                .param("lastError", message.lastError())
                .param("createdAt", toOffset(message.createdAt()))
                .param("processedAt", toOffset(message.processedAt()))
                .update();
    }

    @Override
    public Optional<OutboxMessage> findByEventId(UUID eventId) {
        return jdbc.sql(
                        """
                        SELECT event_id, event_type, schema_version, aggregate_id, trace_id,
                               payload_json, status, attempts, max_attempts, available_at,
                               lease_owner, lease_expires_at, last_error, created_at, processed_at
                        FROM infra_outbox
                        WHERE event_id = :eventId
                        """)
                .param("eventId", eventId)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public List<OutboxMessage> claimAvailableBatch(
            String leaseOwner, Instant now, Instant leaseExpiresAt, int batchSize) {
        return jdbc.sql(
                        """
                        WITH candidates AS (
                            SELECT event_id
                            FROM infra_outbox
                            WHERE (status = 'PENDING' AND available_at <= :now)
                               OR (status = 'PROCESSING' AND lease_expires_at <= :now)
                            ORDER BY available_at ASC, created_at ASC
                            FOR UPDATE SKIP LOCKED
                            LIMIT :batchSize
                        )
                        UPDATE infra_outbox o
                        SET status = 'PROCESSING',
                            lease_owner = :leaseOwner,
                            lease_expires_at = :leaseExpiresAt
                        FROM candidates c
                        WHERE o.event_id = c.event_id
                        RETURNING o.event_id, o.event_type, o.schema_version, o.aggregate_id, o.trace_id,
                                  o.payload_json, o.status, o.attempts, o.max_attempts, o.available_at,
                                  o.lease_owner, o.lease_expires_at, o.last_error, o.created_at, o.processed_at
                        """)
                .param("now", toOffset(now))
                .param("batchSize", batchSize)
                .param("leaseOwner", leaseOwner)
                .param("leaseExpiresAt", toOffset(leaseExpiresAt))
                .query(this::mapRow)
                .list();
    }

    @Override
    public void update(OutboxMessage message) {
        jdbc.sql(
                        """
                        UPDATE infra_outbox
                        SET status = :status,
                            attempts = :attempts,
                            available_at = :availableAt,
                            lease_owner = :leaseOwner,
                            lease_expires_at = :leaseExpiresAt,
                            last_error = :lastError,
                            processed_at = :processedAt
                        WHERE event_id = :eventId
                        """)
                .param("status", message.status().name())
                .param("attempts", message.attempts())
                .param("availableAt", toOffset(message.availableAt()))
                .param("leaseOwner", message.leaseOwner())
                .param("leaseExpiresAt", toOffset(message.leaseExpiresAt()))
                .param("lastError", message.lastError())
                .param("processedAt", toOffset(message.processedAt()))
                .param("eventId", message.eventId())
                .update();
    }

    private OutboxMessage mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime leaseExpiresAt = rs.getObject("lease_expires_at", OffsetDateTime.class);
        OffsetDateTime processedAt = rs.getObject("processed_at", OffsetDateTime.class);
        return new OutboxMessage(
                rs.getObject("event_id", UUID.class),
                rs.getString("event_type"),
                rs.getInt("schema_version"),
                rs.getObject("aggregate_id", UUID.class),
                rs.getString("trace_id"),
                rs.getString("payload_json"),
                OutboxStatus.valueOf(rs.getString("status")),
                rs.getInt("attempts"),
                rs.getInt("max_attempts"),
                rs.getObject("available_at", OffsetDateTime.class).toInstant(),
                rs.getString("lease_owner"),
                leaseExpiresAt != null ? leaseExpiresAt.toInstant() : null,
                rs.getString("last_error"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                processedAt != null ? processedAt.toInstant() : null);
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
