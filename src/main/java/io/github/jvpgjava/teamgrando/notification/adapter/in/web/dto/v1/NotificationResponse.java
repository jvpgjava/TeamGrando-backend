package io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        String type,
        UUID linkedId,
        String title,
        String message,
        Instant readAt,
        Instant createdAt) {}
