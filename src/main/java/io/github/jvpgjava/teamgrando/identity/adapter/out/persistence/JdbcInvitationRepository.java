package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.identity.application.port.out.InvitationRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.Invitation;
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
public class JdbcInvitationRepository implements InvitationRepository {

    private final JdbcClient jdbc;

    public JdbcInvitationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Invitation> findByTokenHash(String tokenHash) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, token_hash, invited_by, expires_at, used_at, revoked_at, created_at
                        FROM identity_invitation
                        WHERE token_hash = :tokenHash
                        """)
                .param("tokenHash", tokenHash)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public void revokePendingByAccountId(UUID accountId, Instant now) {
        jdbc.sql(
                        """
                        UPDATE identity_invitation
                        SET revoked_at = :now
                        WHERE account_id = :accountId AND used_at IS NULL AND revoked_at IS NULL
                        """)
                .param("now", toOffset(now))
                .param("accountId", accountId)
                .update();
    }

    @Override
    public Invitation save(Invitation invitation) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE identity_invitation
                                SET used_at = :usedAt, revoked_at = :revokedAt
                                WHERE id = :id
                                """)
                        .param("usedAt", toOffset(invitation.usedAt()))
                        .param("revokedAt", toOffset(invitation.revokedAt()))
                        .param("id", invitation.id())
                        .update();

        if (updated == 0) {
            jdbc.sql(
                            """
                            INSERT INTO identity_invitation (
                                id, account_id, token_hash, invited_by, expires_at, used_at, revoked_at, created_at
                            ) VALUES (
                                :id, :accountId, :tokenHash, :invitedBy, :expiresAt, :usedAt, :revokedAt, :createdAt
                            )
                            """)
                    .param("id", invitation.id())
                    .param("accountId", invitation.accountId())
                    .param("tokenHash", invitation.tokenHash())
                    .param("invitedBy", invitation.invitedBy())
                    .param("expiresAt", toOffset(invitation.expiresAt()))
                    .param("usedAt", toOffset(invitation.usedAt()))
                    .param("revokedAt", toOffset(invitation.revokedAt()))
                    .param("createdAt", toOffset(invitation.createdAt()))
                    .update();
        }
        return invitation;
    }

    private Invitation mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime usedAt = rs.getObject("used_at", OffsetDateTime.class);
        OffsetDateTime revokedAt = rs.getObject("revoked_at", OffsetDateTime.class);
        return new Invitation(
                rs.getObject("id", UUID.class),
                rs.getObject("account_id", UUID.class),
                rs.getString("token_hash"),
                rs.getObject("invited_by", UUID.class),
                rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                usedAt != null ? usedAt.toInstant() : null,
                revokedAt != null ? revokedAt.toInstant() : null,
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
