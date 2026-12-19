package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.identity.application.port.out.AuthSessionRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.AuthSession;
import io.github.jvpgjava.teamgrando.identity.domain.model.SessionTransport;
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
public class JdbcAuthSessionRepository implements AuthSessionRepository {

    private final JdbcClient jdbc;

    public JdbcAuthSessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<AuthSession> findById(UUID id) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, family_id, refresh_token_hash, transport,
                               device_label, user_agent_masked, ip_masked,
                               created_at, last_used_at, expires_at, absolute_expires_at,
                               rotated_at, revoked_at, revocation_reason
                        FROM identity_session
                        WHERE id = :id
                        """)
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<AuthSession> findByRefreshTokenHash(String refreshTokenHash) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, family_id, refresh_token_hash, transport,
                               device_label, user_agent_masked, ip_masked,
                               created_at, last_used_at, expires_at, absolute_expires_at,
                               rotated_at, revoked_at, revocation_reason
                        FROM identity_session
                        WHERE refresh_token_hash = :hash
                        """)
                .param("hash", refreshTokenHash)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public List<AuthSession> findActiveByAccountId(UUID accountId, Instant now) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, family_id, refresh_token_hash, transport,
                               device_label, user_agent_masked, ip_masked,
                               created_at, last_used_at, expires_at, absolute_expires_at,
                               rotated_at, revoked_at, revocation_reason
                        FROM identity_session
                        WHERE account_id = :accountId
                          AND revoked_at IS NULL
                          AND rotated_at IS NULL
                          AND expires_at > :now
                          AND absolute_expires_at > :now
                        ORDER BY created_at DESC
                        """)
                .param("accountId", accountId)
                .param("now", toOffset(now))
                .query(this::mapRow)
                .list();
    }

    @Override
    public AuthSession save(AuthSession session) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE identity_session
                                SET last_used_at = :lastUsedAt,
                                    rotated_at = :rotatedAt,
                                    revoked_at = :revokedAt,
                                    revocation_reason = :revocationReason
                                WHERE id = :id
                                """)
                        .param("lastUsedAt", toOffset(session.lastUsedAt()))
                        .param("rotatedAt", toOffset(session.rotatedAt()))
                        .param("revokedAt", toOffset(session.revokedAt()))
                        .param("revocationReason", session.revocationReason())
                        .param("id", session.id())
                        .update();

        if (updated == 0) {
            jdbc.sql(
                            """
                            INSERT INTO identity_session (
                                id, account_id, family_id, refresh_token_hash, transport,
                                device_label, user_agent_masked, ip_masked,
                                created_at, last_used_at, expires_at, absolute_expires_at,
                                rotated_at, revoked_at, revocation_reason
                            ) VALUES (
                                :id, :accountId, :familyId, :refreshTokenHash, :transport,
                                :deviceLabel, :userAgentMasked, :ipMasked,
                                :createdAt, :lastUsedAt, :expiresAt, :absoluteExpiresAt,
                                :rotatedAt, :revokedAt, :revocationReason
                            )
                            """)
                    .param("id", session.id())
                    .param("accountId", session.accountId())
                    .param("familyId", session.familyId())
                    .param("refreshTokenHash", session.refreshTokenHash())
                    .param("transport", session.transport().name())
                    .param("deviceLabel", session.deviceLabel())
                    .param("userAgentMasked", session.userAgentMasked())
                    .param("ipMasked", session.ipMasked())
                    .param("createdAt", toOffset(session.createdAt()))
                    .param("lastUsedAt", toOffset(session.lastUsedAt()))
                    .param("expiresAt", toOffset(session.expiresAt()))
                    .param("absoluteExpiresAt", toOffset(session.absoluteExpiresAt()))
                    .param("rotatedAt", toOffset(session.rotatedAt()))
                    .param("revokedAt", toOffset(session.revokedAt()))
                    .param("revocationReason", session.revocationReason())
                    .update();
        }
        return session;
    }

    @Override
    public void revokeFamily(UUID familyId, Instant now, String reason) {
        jdbc.sql(
                        """
                        UPDATE identity_session
                        SET revoked_at = :now, revocation_reason = :reason
                        WHERE family_id = :familyId AND revoked_at IS NULL
                        """)
                .param("now", toOffset(now))
                .param("reason", reason)
                .param("familyId", familyId)
                .update();
    }

    @Override
    public void revokeAllByAccountId(UUID accountId, Instant now, String reason) {
        jdbc.sql(
                        """
                        UPDATE identity_session
                        SET revoked_at = :now, revocation_reason = :reason
                        WHERE account_id = :accountId AND revoked_at IS NULL
                        """)
                .param("now", toOffset(now))
                .param("reason", reason)
                .param("accountId", accountId)
                .update();
    }

    private AuthSession mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime rotatedAt = rs.getObject("rotated_at", OffsetDateTime.class);
        OffsetDateTime revokedAt = rs.getObject("revoked_at", OffsetDateTime.class);
        return new AuthSession(
                rs.getObject("id", UUID.class),
                rs.getObject("account_id", UUID.class),
                rs.getObject("family_id", UUID.class),
                rs.getString("refresh_token_hash"),
                SessionTransport.valueOf(rs.getString("transport")),
                rs.getString("device_label"),
                rs.getString("user_agent_masked"),
                rs.getString("ip_masked"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("last_used_at", OffsetDateTime.class).toInstant(),
                rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                rs.getObject("absolute_expires_at", OffsetDateTime.class).toInstant(),
                rotatedAt != null ? rotatedAt.toInstant() : null,
                revokedAt != null ? revokedAt.toInstant() : null,
                rs.getString("revocation_reason"));
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
