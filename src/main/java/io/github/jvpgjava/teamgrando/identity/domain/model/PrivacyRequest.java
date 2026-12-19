package io.github.jvpgjava.teamgrando.identity.domain.model;

import java.time.Instant;
import java.util.UUID;

public record PrivacyRequest(
        UUID id,
        UUID accountId,
        PrivacyRequestType requestType,
        PrivacyRequestStatus status,
        String reason,
        UUID idempotencyKey,
        String requestHash,
        Instant requestedAt,
        Instant updatedAt) {}
