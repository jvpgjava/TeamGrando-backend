package io.github.jvpgjava.teamgrando.notification.application.port.in;

import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationItem;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationPreference;
import java.util.List;
import java.util.UUID;

public interface NotificationUseCase {

    NotificationPageResult listMyNotifications(ListNotificationsQuery query);

    NotificationItem markAsRead(UUID actorId, UUID notificationId);

    NotificationPreference updateMyPreferences(UpdatePreferencesCommand command);

    record ListNotificationsQuery(UUID actorId, boolean unreadOnly, String cursor, int limit) {}

    record UpdatePreferencesCommand(UUID actorId, boolean inAppEnabled, boolean emailEnabled) {}

    record NotificationPageResult(
            List<NotificationItem> items, String nextCursor, boolean hasMore) {}
}
