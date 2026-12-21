package io.github.jvpgjava.teamgrando.habit.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record HabitTemplateResponse(
        UUID id,
        String code,
        String title,
        String description,
        String frequency,
        String proofPolicy,
        String accessibleAlternative,
        boolean autoApprove,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {}
