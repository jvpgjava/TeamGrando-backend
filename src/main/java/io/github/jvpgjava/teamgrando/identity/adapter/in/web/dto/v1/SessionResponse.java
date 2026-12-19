package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record SessionResponse(
        UUID id,
        String transport,
        String deviceLabel,
        String userAgentMasked,
        String ipMasked,
        Instant createdAt,
        Instant lastUsedAt,
        Instant expiresAt,
        boolean current) {}
