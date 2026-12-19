package io.github.jvpgjava.teamgrando.identity.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record PrivacyRequestResponse(
        UUID id,
        String requestType,
        String status,
        String reason,
        Instant requestedAt,
        Instant updatedAt) {}
