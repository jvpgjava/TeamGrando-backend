package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.identity.application.port.out.PasswordResetTokenRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.PasswordResetToken;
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
public class JdbcPasswordResetTokenRepository implements PasswordResetTokenRepository {

    private final JdbcClient jdbc;

    public JdbcPasswordResetTokenRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<PasswordResetToken> findByTokenHash(String tokenHash) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, token_hash, expires_at, used_at, created_at
                        FROM identity_password_reset_token
                        WHERE token_hash = :tokenHash
                        """)
                .param("tokenHash", tokenHash)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public PasswordResetToken save(PasswordResetToken token) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE identity_password_reset_token
                                SET used_at = :usedAt
                                WHERE id = :id
                                """)
                        .param("usedAt", toOffset(token.usedAt()))
                        .param("id", token.id())
                        .update();

        if (updated == 0) {
            jdbc.sql(
                            """
                            INSERT INTO identity_password_reset_token (
                                id, account_id, token_hash, expires_at, used_at, created_at
                            ) VALUES (
                                :id, :accountId, :tokenHash, :expiresAt, :usedAt, :createdAt
                            )
                            """)
                    .param("id", token.id())
                    .param("accountId", token.accountId())
                    .param("tokenHash", token.tokenHash())
                    .param("expiresAt", toOffset(token.expiresAt()))
                    .param("usedAt", toOffset(token.usedAt()))
                    .param("createdAt", toOffset(token.createdAt()))
                    .update();
        }
        return token;
    }

    private PasswordResetToken mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime usedAt = rs.getObject("used_at", OffsetDateTime.class);
        return new PasswordResetToken(
                rs.getObject("id", UUID.class),
                rs.getObject("account_id", UUID.class),
                rs.getString("token_hash"),
                rs.getObject("expires_at", OffsetDateTime.class).toInstant(),
                usedAt != null ? usedAt.toInstant() : null,
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
