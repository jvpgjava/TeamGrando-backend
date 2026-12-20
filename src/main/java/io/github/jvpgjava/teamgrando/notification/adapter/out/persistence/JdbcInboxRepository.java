package io.github.jvpgjava.teamgrando.notification.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.notification.application.port.out.InboxRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcInboxRepository implements InboxRepository {

    private final JdbcClient jdbc;

    public JdbcInboxRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean tryClaim(String consumerName, UUID eventId, Instant processedAt) {
        int inserted =
                jdbc.sql(
                                """
                                INSERT INTO infra_inbox (consumer_name, event_id, processed_at)
                                VALUES (:consumerName, :eventId, :processedAt)
                                ON CONFLICT (consumer_name, event_id) DO NOTHING
                                """)
                        .param("consumerName", consumerName)
                        .param("eventId", eventId)
                        .param("processedAt", processedAt.atOffset(ZoneOffset.UTC))
                        .update();
        return inserted > 0;
    }
}
