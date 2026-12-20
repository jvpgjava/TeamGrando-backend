package io.github.jvpgjava.teamgrando.notification.application.port.out;

import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationItem;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository {

    Optional<NotificationItem> findById(UUID id);

    List<NotificationItem> findPageByRecipient(
            UUID recipientId,
            boolean unreadOnly,
            Instant cursorCreatedAt,
            UUID cursorId,
            int limitPlusOne);

    boolean insertIfAbsentBySourceEvent(NotificationItem item);

    NotificationItem save(NotificationItem item);
}
