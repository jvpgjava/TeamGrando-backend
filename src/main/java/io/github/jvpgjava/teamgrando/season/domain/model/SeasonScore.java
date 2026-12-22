package io.github.jvpgjava.teamgrando.season.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class SeasonScore {

    private final UUID seasonId;
    private final UUID studentId;
    private long points;
    private Instant updatedAt;
    private long version;

    public SeasonScore(
            UUID seasonId, UUID studentId, long points, Instant updatedAt, long version) {
        this.seasonId = Objects.requireNonNull(seasonId, "seasonId is required");
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.points = Math.max(0L, points);
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static SeasonScore zero(UUID seasonId, UUID studentId, Instant now) {
        return new SeasonScore(seasonId, studentId, 0L, now, 0L);
    }

    public void applyDelta(long delta, Instant now) {
        long next = this.points + delta;
        this.points = Math.max(0L, next);
        this.updatedAt = Objects.requireNonNull(now, "now is required");
    }

    public UUID seasonId() {
        return seasonId;
    }

    public UUID studentId() {
        return studentId;
    }

    public long points() {
        return points;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
