package io.github.jvpgjava.teamgrando.training.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record WorkoutCorrectionResponse(
        UUID id,
        UUID sessionId,
        UUID actorAccountId,
        int revision,
        String reason,
        String changesJson,
        Instant createdAt) {}
