package io.github.jvpgjava.teamgrando.notification.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record NotificationPreference(
        UUID accountId, boolean inAppEnabled, boolean emailEnabled, Instant updatedAt) {

    public NotificationPreference {
        Objects.requireNonNull(accountId, "accountId");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public static NotificationPreference defaultsFor(UUID accountId, Instant now) {
        return new NotificationPreference(accountId, true, true, now);
    }
}
