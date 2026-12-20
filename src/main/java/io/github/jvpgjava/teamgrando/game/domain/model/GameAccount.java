package io.github.jvpgjava.teamgrando.game.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class GameAccount {

    private final UUID studentId;
    private int currentLevel;
    private int highestLevelAchieved;
    private final Instant createdAt;
    private Instant updatedAt;
    private long version;

    public GameAccount(
            UUID studentId,
            int currentLevel,
            int highestLevelAchieved,
            Instant createdAt,
            Instant updatedAt,
            long version) {
        this.studentId = Objects.requireNonNull(studentId, "studentId is required");
        this.currentLevel = Math.max(1, currentLevel);
        this.highestLevelAchieved = Math.max(this.currentLevel, highestLevelAchieved);
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt is required");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt is required");
        this.version = version;
    }

    public static GameAccount initialize(UUID studentId, Instant now) {
        return new GameAccount(studentId, 1, 1, now, now, 0L);
    }

    public int applyNetXpAndReturnNewMilestoneLevels(long netXp, Instant now) {
        int recalculated = LevelPolicy.levelForNetXp(netXp);
        int previousHighest = this.highestLevelAchieved;
        this.currentLevel = recalculated;
        int newlyAwardableLevels = 0;
        if (recalculated > previousHighest) {
            newlyAwardableLevels = recalculated - previousHighest;
            this.highestLevelAchieved = recalculated;
        }
        this.updatedAt = Objects.requireNonNull(now, "now is required");
        return newlyAwardableLevels;
    }

    public UUID studentId() {
        return studentId;
    }

    public int currentLevel() {
        return currentLevel;
    }

    public int highestLevelAchieved() {
        return highestLevelAchieved;
    }

    public Instant createdAt() {
        return createdAt;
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
