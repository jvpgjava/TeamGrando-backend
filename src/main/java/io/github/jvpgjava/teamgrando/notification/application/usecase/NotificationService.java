package io.github.jvpgjava.teamgrando.notification.application.usecase;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.common.time.TimeProvider;
import io.github.jvpgjava.teamgrando.common.tx.TransactionPort;
import io.github.jvpgjava.teamgrando.notification.application.port.in.NotificationUseCase;
import io.github.jvpgjava.teamgrando.notification.application.port.out.NotificationPreferenceRepository;
import io.github.jvpgjava.teamgrando.notification.application.port.out.NotificationRepository;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationItem;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationPreference;
import io.github.jvpgjava.teamgrando.notification.domain.model.NotificationType;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

public final class NotificationService implements NotificationUseCase {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final TransactionPort transactionPort;
    private final TimeProvider timeProvider;

    public NotificationService(
            NotificationRepository notificationRepository,
            NotificationPreferenceRepository preferenceRepository,
            TransactionPort transactionPort,
            TimeProvider timeProvider) {
        this.notificationRepository = notificationRepository;
        this.preferenceRepository = preferenceRepository;
        this.transactionPort = transactionPort;
        this.timeProvider = timeProvider;
    }

    @Override
    public NotificationPageResult listMyNotifications(ListNotificationsQuery query) {
        int effectiveLimit =
                query.limit() <= 0 ? DEFAULT_LIMIT : Math.min(query.limit(), MAX_LIMIT);
        CursorKey cursor = decodeCursor(query.cursor());

        List<NotificationItem> fetched =
                notificationRepository.findPageByRecipient(
                        query.actorId(),
                        query.unreadOnly(),
                        cursor != null ? cursor.createdAt() : null,
                        cursor != null ? cursor.id() : null,
                        effectiveLimit + 1);
        boolean hasMore = fetched.size() > effectiveLimit;
        List<NotificationItem> items = hasMore ? fetched.subList(0, effectiveLimit) : fetched;
        String nextCursor = hasMore && !items.isEmpty() ? encodeCursor(items.getLast()) : null;
        return new NotificationPageResult(items, nextCursor, hasMore);
    }

    @Override
    public NotificationItem markAsRead(UUID actorId, UUID notificationId) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            NotificationItem item =
                    notificationRepository
                            .findById(notificationId)
                            .filter(found -> found.recipientId().equals(actorId))
                            .orElseThrow(() ->
                                    new ApplicationException(
                                            ErrorCode.RESOURCE_NOT_FOUND,
                                            "Notificação não encontrada."));
            item.markRead(now);
            return notificationRepository.save(item);
        });
    }

    @Override
    public NotificationPreference updateMyPreferences(UpdatePreferencesCommand command) {
        Instant now = timeProvider.now();
        return transactionPort.executeInTransaction(() -> {
            NotificationPreference updated =
                    new NotificationPreference(
                            command.actorId(), command.inAppEnabled(), command.emailEnabled(), now);
            return preferenceRepository.save(updated);
        });
    }

    public boolean deliverEventNotification(
            UUID recipientId,
            NotificationType type,
            UUID linkedId,
            String title,
            String message,
            UUID sourceEventId) {
        Instant now = timeProvider.now();
        NotificationPreference prefs =
                preferenceRepository
                        .findByAccountId(recipientId)
                        .orElseGet(() -> NotificationPreference.defaultsFor(recipientId, now));
        if (!prefs.inAppEnabled() && type != NotificationType.SYSTEM_SECURITY) {
            return false;
        }
        NotificationItem item =
                new NotificationItem(
                        UUID.randomUUID(),
                        recipientId,
                        type,
                        linkedId,
                        title,
                        message,
                        sourceEventId,
                        null,
                        now);
        return notificationRepository.insertIfAbsentBySourceEvent(item);
    }

    private static String encodeCursor(NotificationItem item) {
        String raw = item.createdAt().toEpochMilli() + ":" + item.id();
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private static CursorKey decodeCursor(String cursor) {
        if (cursor == null || cursor.isBlank()) {
            return null;
        }
        try {
            String decoded =
                    new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = decoded.split(":", 2);
            if (parts.length != 2) {
                throw new IllegalArgumentException("Invalid cursor");
            }
            return new CursorKey(
                    Instant.ofEpochMilli(Long.parseLong(parts[0])), UUID.fromString(parts[1]));
        } catch (IllegalArgumentException ex) {
            throw new ApplicationException(
                    ErrorCode.VALIDATION_ERROR, "Cursor de paginação inválido.");
        }
    }

    private record CursorKey(Instant createdAt, UUID id) {}
}
