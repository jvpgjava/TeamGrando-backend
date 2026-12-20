package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record WorkoutSessionResponse(
        UUID id,
        UUID studentId,
        UUID assignmentId,
        UUID planVersionId,
        UUID planDayId,
        String status,
        Instant startedAt,
        Instant finishedAt,
        UUID clientId,
        String cancelReason,
        String notes,
        int revision,
        Instant createdAt,
        Instant updatedAt,
        long version,
        List<WorkoutSetResponse> sets,
        List<WorkoutCorrectionResponse> corrections) {}
