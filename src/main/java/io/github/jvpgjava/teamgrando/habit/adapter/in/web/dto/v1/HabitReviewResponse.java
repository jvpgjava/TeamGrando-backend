package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record HabitReviewResponse(
        UUID id,
        UUID checkinId,
        UUID reviewerId,
        String decision,
        String reason,
        Instant createdAt) {}
