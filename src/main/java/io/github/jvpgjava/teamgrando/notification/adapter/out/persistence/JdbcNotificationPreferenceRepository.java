package io.github.jvpgjava.teamgrando.notification.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.notification.application.port.out.NotificationPreferenceRepository;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationPreference;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcNotificationPreferenceRepository implements NotificationPreferenceRepository {

    private final JdbcClient jdbc;

    public JdbcNotificationPreferenceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<NotificationPreference> findByAccountId(UUID accountId) {
        return jdbc.sql(
                        """
                        SELECT account_id, in_app_enabled, email_enabled, updated_at
                        FROM notification_preference
                        WHERE account_id = :accountId
                        """)
                .param("accountId", accountId)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public NotificationPreference save(NotificationPreference preference) {
        jdbc.sql(
                        """
                        INSERT INTO notification_preference (account_id, in_app_enabled, email_enabled, updated_at)
                        VALUES (:accountId, :inAppEnabled, :emailEnabled, :updatedAt)
                        ON CONFLICT (account_id) DO UPDATE
                        SET in_app_enabled = EXCLUDED.in_app_enabled,
                            email_enabled = EXCLUDED.email_enabled,
                            updated_at = EXCLUDED.updated_at
                        """)
                .param("accountId", preference.accountId())
                .param("inAppEnabled", preference.inAppEnabled())
                .param("emailEnabled", preference.emailEnabled())
                .param("updatedAt", preference.updatedAt().atOffset(ZoneOffset.UTC))
                .update();
        return preference;
    }

    private NotificationPreference mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new NotificationPreference(
                rs.getObject("account_id", UUID.class),
                rs.getBoolean("in_app_enabled"),
                rs.getBoolean("email_enabled"),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
