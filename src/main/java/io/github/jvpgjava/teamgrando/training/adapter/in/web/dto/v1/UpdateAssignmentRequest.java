package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.training.domain.model.AssignmentStatus;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdateAssignmentRequest(
        LocalDate validFrom,
        LocalDate validTo,
        Boolean clearValidTo,
        AssignmentStatus status,
        @Size(max = 500) String notes) {}
