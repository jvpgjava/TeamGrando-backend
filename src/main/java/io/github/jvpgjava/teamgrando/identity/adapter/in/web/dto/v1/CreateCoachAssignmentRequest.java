package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public record CreateCoachAssignmentRequest(
        @NotNull UUID coachId, @NotNull UUID studentId, Instant validFrom, Instant validTo) {}
