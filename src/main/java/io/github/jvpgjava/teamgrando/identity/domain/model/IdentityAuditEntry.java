package io.github.jvpgjava.teamgrando.identity.domain.model;

import java.time.Instant;
import java.util.UUID;

public record IdentityAuditEntry(
        UUID id,
        UUID actorAccountId,
        String action,
        String targetType,
        String targetId,
        AuditOutcome outcome,
        String reason,
        String traceId,
        Instant occurredAt) {}
