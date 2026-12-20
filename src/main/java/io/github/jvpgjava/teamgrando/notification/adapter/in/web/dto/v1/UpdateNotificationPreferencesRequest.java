package io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotNull;

public record UpdateNotificationPreferencesRequest(
        @NotNull Boolean inAppEnabled, @NotNull Boolean emailEnabled) {}
