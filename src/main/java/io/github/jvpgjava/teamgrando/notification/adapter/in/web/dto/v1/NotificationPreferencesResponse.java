package io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record NotificationPreferencesResponse(
        UUID accountId, boolean inAppEnabled, boolean emailEnabled, Instant updatedAt) {}
