package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.training.domain.model.ReplacementPolicy;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CreateAssignmentRequest(
        @NotNull UUID studentId,
        @NotNull UUID planVersionId,
        @NotNull LocalDate validFrom,
        LocalDate validTo,
        ReplacementPolicy replacementPolicy,
        @Size(max = 500) String notes) {}
