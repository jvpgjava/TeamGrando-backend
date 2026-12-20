package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public record StartWorkoutSessionRequest(
        @NotNull UUID assignmentId,
        @NotNull UUID dayId,
        @NotNull UUID clientId,
        Instant startedAt,
        @Size(max = 1000) String notes) {}
