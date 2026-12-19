package io.github.jvpgjava.teamgrando.identity.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.identity.application.port.out.ConsentRepository;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentChoice;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentPurpose;
import io.github.jvpgjava.teamgrando.identity.domain.model.ConsentRecord;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcConsentRepository implements ConsentRepository {

    private final JdbcClient jdbc;

    public JdbcConsentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<ConsentRecord> findByAccountId(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT id, account_id, policy_version, purpose, choice, recorded_at
                        FROM identity_consent
                        WHERE account_id = :accountId
                        ORDER BY recorded_at DESC, id DESC
                        """)
                .param("accountId", accountId)
                .query(this::mapRow)
                .list();
    }

    @Override
    public ConsentRecord save(ConsentRecord record) {
        jdbc.sql(
                        """
                        INSERT INTO identity_consent (
                            id, account_id, policy_version, purpose, choice, recorded_at
                        ) VALUES (
                            :id, :accountId, :policyVersion, :purpose, :choice, :recordedAt
                        )
                        """)
                .param("id", record.id())
                .param("accountId", record.accountId())
                .param("policyVersion", record.policyVersion())
                .param("purpose", record.purpose().name())
                .param("choice", record.choice().name())
                .param("recordedAt", record.recordedAt().atOffset(ZoneOffset.UTC))
                .update();
        return record;
    }

    private ConsentRecord mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new ConsentRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("account_id", UUID.class),
                rs.getString("policy_version"),
                ConsentPurpose.valueOf(rs.getString("purpose")),
                ConsentChoice.valueOf(rs.getString("choice")),
                rs.getObject("recorded_at", OffsetDateTime.class).toInstant());
    }
}
