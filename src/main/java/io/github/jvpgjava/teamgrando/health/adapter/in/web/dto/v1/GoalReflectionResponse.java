package io.github.jvpgjava.teamgrando.health.adapter.in.web.dto.v1;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record GoalReflectionResponse(
        UUID id,
        UUID goalId,
        UUID studentId,
        LocalDate reflectionDate,
        String note,
        String moodTag,
        boolean requestNeutralCredit,
        Instant createdAt) {}
