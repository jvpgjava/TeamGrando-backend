package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record HabitAppealResponse(
        UUID id,
        UUID checkinId,
        UUID reviewId,
        UUID studentId,
        String reason,
        String status,
        String resolutionReason,
        UUID resolvedBy,
        Instant createdAt,
        Instant resolvedAt) {}
