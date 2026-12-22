package io.github.jvpgjava.teamgrando.season.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.season.domain.exception.SeasonException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class SeasonParticipation {

    private final UUID seasonId;
    private final UUID studentId;
    private String displayHandle;
    private boolean optedIn;
    private Instant optedInAt;
    private Instant optedOutAt;
    private Instant updatedAt;

    public SeasonParticipation(
            UUID seasonId,
            UUID studentId,
            String displayHandle,
            boolean optedIn,
            Instant optedInAt,
            Instant optedOutAt,
            Instant updatedAt) {
        this.seasonId = Objects.requireNonNull(seasonId, "seasonId is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.displayHandle = sanitizeHandle(displayHandle, studentId);
        this.optedIn = optedIn;
        this.optedInAt = Objects.requireNonNull(optedInAt, "optedInAt is required");
        this.optedOutAt = optedOutAt;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
    }

    public static SeasonParticipation optIn(
            UUID seasonId, UUID studentId, String requestedHandle, Instant now) {
        return new SeasonParticipation(seasonId, studentId, requestedHandle, true, now, null, now);
    }

    public void reOptIn(String requestedHandle, Instant now) {
        if (requestedHandle != null && !requestedHandle.isBlank()) {
            this.displayHandle = sanitizeHandle(requestedHandle, studentId);
        }
        this.optedIn = true;
        this.optedOutAt = null;
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public void optOut(Instant now) {
        this.optedIn = false;
        this.optedOutAt = Objects.requireNonNull(now, "now is required");
        this.updatedAt = now;
    }

    public static String sanitizeHandle(String raw, UUID studentId) {
        if (raw == null || raw.isBlank()) {
            return "Atleta-" + studentId.toString().substring(0, 8);
        }
        String trimmed = raw.trim();
        if (trimmed.contains("@")) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Apelido público da temporada não pode conter e-mail.");
        }
        if (trimmed.length() < 2 || trimmed.length() > 48) {
            throw new SeasonException(
                    ErrorCode.UNPROCESSABLE_ENTITY,
                    "Apelido público da temporada deve ter entre 2 e 48 caracteres.");
        }
        return trimmed;
    }

    public UUID seasonId() {
        return seasonId;
    }

    public UUID studentId() {
        return studentId;
    }

    public String displayHandle() {
        return displayHandle;
    }

    public boolean optedIn() {
        return optedIn;
    }

    public Instant optedInAt() {
        return optedInAt;
    }

    public Instant optedOutAt() {
        return optedOutAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
