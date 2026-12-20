package io.github.jvpgjava.teamgrando.notification.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.notification.application.port.out.NotificationRepository;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationItem;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationType;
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
public class JdbcNotificationRepository implements NotificationRepository {

    private final JdbcClient jdbc;

    public JdbcNotificationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<NotificationItem> findById(UUID id) {
        return jdbc.sql(
                        """
                        SELECT id, recipient_id, type, linked_id, title, message, source_event_id, read_at, created_at
                        FROM notification_item
                        WHERE id = :id
                        """)
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public List<NotificationItem> findPageByRecipient(
            UUID recipientId,
            boolean unreadOnly,
            Instant cursorCreatedAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT id, recipient_id, type, linked_id, title, message, source_event_id, read_at, created_at
                        FROM notification_item
                        WHERE recipient_id = :recipientId
                        """);
        if (unreadOnly) {
            sql.append(" AND read_at IS NULL");
        }
        if (cursorCreatedAt != null && cursorId != null) {
            sql.append(
                    " AND (created_at < :cursorCreatedAt OR (created_at = :cursorCreatedAt AND id <"
                            + " :cursorId))");
        }
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT :limit");

        JdbcClient.StatementSpec spec = jdbc.sql(sql.toString()).param("recipientId", recipientId);
        if (cursorCreatedAt != null && cursorId != null) {
            spec =
                    spec.param("cursorCreatedAt", cursorCreatedAt.atOffset(ZoneOffset.UTC))
                            .param("cursorId", cursorId);
        }
        return spec.param("limit", limitPlusOne).query(this::mapRow).list();
    }

    @Override
    public boolean insertIfAbsentBySourceEvent(NotificationItem item) {
        int inserted =
                jdbc.sql(
                                """
                                INSERT INTO notification_item (
                                    id, recipient_id, type, linked_id, title, message, source_event_id, read_at, created_at
                                ) VALUES (
                                    :id, :recipientId, :type, :linkedId, :title, :message, :sourceEventId, :readAt, :createdAt
                                )
                                ON CONFLICT (recipient_id, source_event_id) WHERE source_event_id IS NOT NULL
                                DO NOTHING
                                """)
                        .param("id", item.id())
                        .param("recipientId", item.recipientId())
                        .param("type", item.type().name())
                        .param("linkedId", item.linkedId())
                        .param("title", item.title())
                        .param("message", item.message())
                        .param("sourceEventId", item.sourceEventId())
                        .param("readAt", toOffset(item.readAt()))
                        .param("createdAt", toOffset(item.createdAt()))
                        .update();
        return inserted > 0;
    }

    @Override
    public NotificationItem save(NotificationItem item) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE notification_item
                                SET read_at = :readAt
                                WHERE id = :id
                                """)
                        .param("readAt", toOffset(item.readAt()))
                        .param("id", item.id())
                        .update();
        if (updated == 0) {
            insertIfAbsentBySourceEvent(item);
        }
        return item;
    }

    private NotificationItem mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime readAt = rs.getObject("read_at", OffsetDateTime.class);
        return new NotificationItem(
                rs.getObject("id", UUID.class),
                rs.getObject("recipient_id", UUID.class),
                NotificationType.valueOf(rs.getString("type")),
                rs.getObject("linked_id", UUID.class),
                rs.getString("title"),
                rs.getString("message"),
                rs.getObject("source_event_id", UUID.class),
                readAt != null ? readAt.toInstant() : null,
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
