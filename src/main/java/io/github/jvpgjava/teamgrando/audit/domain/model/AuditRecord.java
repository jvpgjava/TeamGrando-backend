package io.github.jvpgjava.teamgrando.audit.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record AuditRecord(
        UUID id,
        UUID actorAccountId,
        String action,
        String targetType,
        String targetId,
        AuditOutcome outcome,
        String reason,
        String traceId,
        Instant occurredAt) {

    public AuditRecord {
        Objects.requireNonNull(id, "id");
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("action is required");
        }
        if (targetType == null || targetType.isBlank()) {
            throw new IllegalArgumentException("targetType is required");
        }
        Objects.requireNonNull(outcome, "outcome");
        Objects.requireNonNull(occurredAt, "occurredAt");
        reason = sanitize(reason, 160);
        targetId = sanitize(targetId, 64);
        traceId = sanitize(traceId, 64);
    }

    private static String sanitize(String value, int maxLen) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String clean = value.replaceAll("[\\r\\n\\t]", " ").trim();
        return clean.length() <= maxLen ? clean : clean.substring(0, maxLen);
    }
}
