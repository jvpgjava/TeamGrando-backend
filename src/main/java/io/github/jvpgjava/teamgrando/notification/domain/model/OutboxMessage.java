package io.github.jvpgjava.teamgrando.notification.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ApplicationException;
import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class OutboxMessage {

    private final UUID eventId;
    private final String eventType;
    private final int schemaVersion;
    private final UUID aggregateId;
    private final String traceId;
    private final String payloadJson;
    private OutboxStatus status;
    private int attempts;
    private final int maxAttempts;
    private Instant availableAt;
    private String leaseOwner;
    private Instant leaseExpiresAt;
    private String lastError;
    private final Instant createdAt;
    private Instant processedAt;

    public OutboxMessage(
            UUID eventId,
            String eventType,
            int schemaVersion,
            UUID aggregateId,
            String traceId,
            String payloadJson,
            OutboxStatus status,
            int attempts,
            int maxAttempts,
            Instant availableAt,
            String leaseOwner,
            Instant leaseExpiresAt,
            String lastError,
            Instant createdAt,
            Instant processedAt) {
        this.eventId = Objects.requireNonNull(eventId, "eventId");
        this.eventType = Objects.requireNonNull(eventType, "eventType");
        this.schemaVersion = schemaVersion;
        this.aggregateId = Objects.requireNonNull(aggregateId, "aggregateId");
        this.traceId = traceId;
        this.payloadJson = Objects.requireNonNull(payloadJson, "payloadJson");
        this.status = Objects.requireNonNull(status, "status");
        this.attempts = attempts;
        this.maxAttempts = maxAttempts;
        this.availableAt = Objects.requireNonNull(availableAt, "availableAt");
        this.leaseOwner = leaseOwner;
        this.leaseExpiresAt = leaseExpiresAt;
        this.lastError = lastError;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.processedAt = processedAt;
    }

    public void markProcessed(Instant now) {
        this.status = OutboxStatus.PROCESSED;
        this.processedAt = now;
        this.leaseOwner = null;
        this.leaseExpiresAt = null;
        this.lastError = null;
    }

    public void recordFailure(String safeError, Instant now, Duration baseBackoff) {
        this.attempts += 1;
        this.leaseOwner = null;
        this.leaseExpiresAt = null;
        this.lastError = sanitize(safeError);
        if (this.attempts >= this.maxAttempts) {
            this.status = OutboxStatus.DEAD_LETTER;
        } else {
            this.status = OutboxStatus.PENDING;
            long multiplier = 1L << Math.min(this.attempts - 1, 10);
            this.availableAt = now.plus(baseBackoff.multipliedBy(multiplier));
        }
    }

    public void redrive(Instant now) {
        if (this.status != OutboxStatus.DEAD_LETTER) {
            throw new ApplicationException(
                    ErrorCode.CONFLICT, "Somente mensagens em DEAD_LETTER podem sofrer redrive.");
        }
        this.status = OutboxStatus.PENDING;
        this.attempts = 0;
        this.availableAt = now;
        this.leaseOwner = null;
        this.leaseExpiresAt = null;
        this.lastError = null;
    }

    private static String sanitize(String error) {
        if (error == null || error.isBlank()) {
            return "PROCESSING_ERROR";
        }
        String clean = error.replaceAll("[\\r\\n\\t]", " ").trim();
        return clean.length() <= 240 ? clean : clean.substring(0, 240);
    }

    public UUID eventId() {
        return eventId;
    }

    public String eventType() {
        return eventType;
    }

    public int schemaVersion() {
        return schemaVersion;
    }

    public UUID aggregateId() {
        return aggregateId;
    }

    public String traceId() {
        return traceId;
    }

    public String payloadJson() {
        return payloadJson;
    }

    public OutboxStatus status() {
        return status;
    }

    public int attempts() {
        return attempts;
    }

    public int maxAttempts() {
        return maxAttempts;
    }

    public Instant availableAt() {
        return availableAt;
    }

    public String leaseOwner() {
        return leaseOwner;
    }

    public Instant leaseExpiresAt() {
        return leaseExpiresAt;
    }

    public String lastError() {
        return lastError;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant processedAt() {
        return processedAt;
    }
}
