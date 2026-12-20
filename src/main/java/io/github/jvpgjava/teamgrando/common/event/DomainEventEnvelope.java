package io.github.jvpgjava.teamgrando.common.event;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public record DomainEventEnvelope(
        UUID eventId,
        String type,
        int schemaVersion,
        UUID aggregateId,
        Instant occurredAt,
        String traceId,
        Map<String, String> payload) {

    public DomainEventEnvelope {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(type, "type");
        if (schemaVersion < 1) {
            throw new IllegalArgumentException("schemaVersion must be >= 1");
        }
        Objects.requireNonNull(aggregateId, "aggregateId");
        Objects.requireNonNull(occurredAt, "occurredAt");
        payload = payload == null ? Map.of() : Map.copyOf(payload);
    }
}
