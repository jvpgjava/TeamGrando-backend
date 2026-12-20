package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TrainingAssignmentResponse(
        UUID id,
        UUID studentId,
        UUID coachId,
        UUID planVersionId,
        String status,
        LocalDate validFrom,
        LocalDate validTo,
        String notes,
        Instant createdAt,
        Instant updatedAt,
        long version,
        PlanVersionResponse planVersion) {}
