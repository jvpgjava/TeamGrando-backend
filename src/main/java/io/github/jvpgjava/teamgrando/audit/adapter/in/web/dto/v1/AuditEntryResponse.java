package io.github.jvpgjava.teamgrando.audit.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record AuditEntryResponse(
        UUID id,
        UUID actorAccountId,
        String action,
        String targetType,
        String targetId,
        String outcome,
        String reason,
        String traceId,
        Instant occurredAt) {}
