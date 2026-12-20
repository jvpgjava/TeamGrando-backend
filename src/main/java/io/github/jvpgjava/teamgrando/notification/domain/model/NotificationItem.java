package io.github.jvpgjava.teamgrando.notification.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class NotificationItem {

    private final UUID id;
    private final UUID recipientId;
    private final NotificationType type;
    private final UUID linkedId;
    private final String title;
    private final String message;
    private final UUID sourceEventId;
    private Instant readAt;
    private final Instant createdAt;

    public NotificationItem(
            UUID id,
            UUID recipientId,
            NotificationType type,
            UUID linkedId,
            String title,
            String message,
            UUID sourceEventId,
            Instant readAt,
            Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.recipientId = Objects.requireNonNull(recipientId, "recipientId");
        this.type = Objects.requireNonNull(type, "type");
        this.linkedId = linkedId;
        this.title = Objects.requireNonNull(title, "title");
        this.message = Objects.requireNonNull(message, "message");
        this.sourceEventId = sourceEventId;
        this.readAt = readAt;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public void markRead(Instant now) {
        if (this.readAt == null) {
            this.readAt = now;
        }
    }

    public UUID id() {
        return id;
    }

    public UUID recipientId() {
        return recipientId;
    }

    public NotificationType type() {
        return type;
    }

    public UUID linkedId() {
        return linkedId;
    }

    public String title() {
        return title;
    }

    public String message() {
        return message;
    }

    public UUID sourceEventId() {
        return sourceEventId;
    }

    public Instant readAt() {
        return readAt;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
