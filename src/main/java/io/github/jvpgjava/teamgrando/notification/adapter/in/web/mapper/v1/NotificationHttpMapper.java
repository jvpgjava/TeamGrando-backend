package io.github.jvpgjava.teamgrando.notification.adapter.in.web.mapper.v1;

import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationPageResponse;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationPreferencesResponse;
import io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1.NotificationResponse;
import io.github.jvpgjava.teamgrando.notification.application.port.in.NotificationUseCase;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationItem;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationPreference;
import org.springframework.stereotype.Component;

@Component
public class NotificationHttpMapper {

    public NotificationResponse toNotificationResponse(NotificationItem item) {
        return new NotificationResponse(
                item.id(),
                item.type().name(),
                item.linkedId(),
                item.title(),
                item.message(),
                item.readAt(),
                item.createdAt());
    }

    public NotificationPageResponse toPageResponse(
            NotificationUseCase.NotificationPageResult page) {
        return new NotificationPageResponse(
                page.items().stream().map(this::toNotificationResponse).toList(),
                page.nextCursor(),
                page.hasMore());
    }

    public NotificationPreferencesResponse toPreferencesResponse(
            NotificationPreference preference) {
        return new NotificationPreferencesResponse(
                preference.accountId(),
                preference.inAppEnabled(),
                preference.emailEnabled(),
                preference.updatedAt());
    }
}
