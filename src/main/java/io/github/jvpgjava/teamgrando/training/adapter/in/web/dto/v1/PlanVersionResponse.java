package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record PlanVersionResponse(
        UUID id,
        UUID planId,
        int versionNumber,
        String status,
        String title,
        String description,
        Instant publishedAt,
        Instant updatedAt,
        long version,
        List<PlanDayResponse> days) {}
