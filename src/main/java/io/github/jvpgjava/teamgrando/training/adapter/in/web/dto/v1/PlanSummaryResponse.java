package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record PlanSummaryResponse(
        UUID id,
        UUID coachId,
        String title,
        String description,
        boolean archived,
        UUID draftVersionId,
        Integer latestPublishedVersionNumber,
        Instant createdAt,
        Instant updatedAt) {}
