package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record SeasonParticipationResponse(
        UUID seasonId,
        UUID studentId,
        String displayHandle,
        boolean optedIn,
        Instant optedInAt,
        Instant updatedAt) {}
