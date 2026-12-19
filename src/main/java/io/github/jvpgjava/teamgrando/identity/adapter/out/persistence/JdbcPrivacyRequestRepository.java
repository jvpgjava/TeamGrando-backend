package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.identity.application.port.out.PrivacyRequestRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequest;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequestStatus;
import io.github.jvpgjava.teamgrando.identity.domain.model.PrivacyRequestType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcPrivacyRequestRepository implements PrivacyRequestRepository {

    private final JdbcClient jdbc;

    public JdbcPrivacyRequestRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PrivacyRequest> findById(UUID id) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, request_type, status, reason, idempotency_key,
                               request_hash, requested_at, updated_at
                        FROM identity_privacy_request
                        WHERE id = :id
                        """)
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<PrivacyRequest> findByAccountIdAndIdempotencyKey(
            UUID accountId, UUID idempotencyKey) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, request_type, status, reason, idempotency_key,
                               request_hash, requested_at, updated_at
                        FROM identity_privacy_request
                        WHERE account_id = :accountId AND idempotency_key = :idempotencyKey
                        """)
                .param("accountId", accountId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public PrivacyRequest save(PrivacyRequest request) {
        jdbc.sql(
                        """
                        INSERT INTO identity_privacy_request (
                            id, account_id, request_type, status, reason, idempotency_key,
                            request_hash, requested_at, updated_at
                        ) VALUES (
                            :id, :accountId, :requestType, :status, :reason, :idempotencyKey,
                            :requestHash, :requestedAt, :updatedAt
                        )
                        """)
                .param("id", request.id())
                .param("accountId", request.accountId())
                .param("requestType", request.requestType().name())
                .param("status", request.status().name())
                .param("reason", request.reason())
                .param("idempotencyKey", request.idempotencyKey())
                .param("requestHash", request.requestHash())
                .param("requestedAt", request.requestedAt().atOffset(ZoneOffset.UTC))
                .param("updatedAt", request.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
        return request;
    }

    private PrivacyRequest mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new PrivacyRequest(
                rs.getObject("id", UUID.class),
                rs.getObject("account_id", UUID.class),
                PrivacyRequestType.valueOf(rs.getString("request_type")),
                PrivacyRequestStatus.valueOf(rs.getString("status")),
                rs.getString("reason"),
                rs.getObject("idempotency_key", UUID.class),
                rs.getString("request_hash"),
                rs.getObject("requested_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
