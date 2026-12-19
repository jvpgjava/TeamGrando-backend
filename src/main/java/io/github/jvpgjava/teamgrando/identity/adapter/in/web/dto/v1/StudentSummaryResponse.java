package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record StudentSummaryResponse(
        UUID id,
        String email,
        String displayName,
        String status,
        Instant createdAt,
        long version) {}
