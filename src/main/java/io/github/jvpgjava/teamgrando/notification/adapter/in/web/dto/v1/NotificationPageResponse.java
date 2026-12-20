package io.github.jvpgjava.teamgrando.notification.adapter.in.web.dto.v1;

import java.util.List;

public record NotificationPageResponse(
        List<NotificationResponse> items, String nextCursor, boolean hasMore) {}
