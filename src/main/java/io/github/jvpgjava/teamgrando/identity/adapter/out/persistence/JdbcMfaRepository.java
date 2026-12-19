package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.identity.application.port.out.MfaRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactor;
import io.github.jvpgjava.teamgrando.identity.domain.model.MfaFactorStatus;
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
public class JdbcMfaRepository implements MfaRepository {

    private final JdbcClient jdbc;

    public JdbcMfaRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<MfaFactor> findFactorByAccountId(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, secret_encrypted, status, enrolled_at, verified_at, last_used_step
                        FROM identity_mfa_factor
                        WHERE account_id = :accountId
                        """)
                .param("accountId", accountId)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public MfaFactor saveFactor(MfaFactor factor) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE identity_mfa_factor
                                SET secret_encrypted = :secretEncrypted,
                                    status = :status,
                                    verified_at = :verifiedAt,
                                    last_used_step = :lastUsedStep
                                WHERE id = :id
                                """)
                        .param("secretEncrypted", factor.secretEncrypted())
                        .param("status", factor.status().name())
                        .param("verifiedAt", toOffset(factor.verifiedAt()))
                        .param("lastUsedStep", factor.lastUsedStep())
                        .param("id", factor.id())
                        .update();

        if (updated == 0) {
            jdbc.sql(
                            """
                            INSERT INTO identity_mfa_factor (
                                id, account_id, secret_encrypted, status, enrolled_at, verified_at, last_used_step
                            ) VALUES (
                                :id, :accountId, :secretEncrypted, :status, :enrolledAt, :verifiedAt, :lastUsedStep
                            )
                            """)
                    .param("id", factor.id())
                    .param("accountId", factor.accountId())
                    .param("secretEncrypted", factor.secretEncrypted())
                    .param("status", factor.status().name())
                    .param("enrolledAt", toOffset(factor.enrolledAt()))
                    .param("verifiedAt", toOffset(factor.verifiedAt()))
                    .param("lastUsedStep", factor.lastUsedStep())
                    .update();
        }
        return factor;
    }

    @Override
    public void replaceRecoveryCodeHashes(UUID accountId, List<String> codeHashes, Instant now) {
        jdbc.sql("DELETE FROM identity_mfa_recovery_code WHERE account_id = :accountId")
                .param("accountId", accountId)
                .update();
        for (String hash : codeHashes) {
            jdbc.sql(
                            """
                            INSERT INTO identity_mfa_recovery_code (id, account_id, code_hash, created_at)
                            VALUES (:id, :accountId, :codeHash, :createdAt)
                            """)
                    .param("id", UUID.randomUUID())
                    .param("accountId", accountId)
                    .param("codeHash", hash)
                    .param("createdAt", toOffset(now))
                    .update();
        }
    }

    @Override
    public boolean consumeRecoveryCodeHash(UUID accountId, String codeHash, Instant now) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE identity_mfa_recovery_code
                                SET used_at = :now
                                WHERE account_id = :accountId
                                  AND code_hash = :codeHash
                                  AND used_at IS NULL
                                """)
                        .param("now", toOffset(now))
                        .param("accountId", accountId)
                        .param("codeHash", codeHash)
                        .update();
        return updated > 0;
    }

    private MfaFactor mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime verifiedAt = rs.getObject("verified_at", OffsetDateTime.class);
        long rawStep = rs.getLong("last_used_step");
        Long lastUsedStep = rs.wasNull() ? null : rawStep;
        return new MfaFactor(
                rs.getObject("id", UUID.class),
                rs.getObject("account_id", UUID.class),
                rs.getString("secret_encrypted"),
                MfaFactorStatus.valueOf(rs.getString("status")),
                rs.getObject("enrolled_at", OffsetDateTime.class).toInstant(),
                verifiedAt != null ? verifiedAt.toInstant() : null,
                lastUsedStep);
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
