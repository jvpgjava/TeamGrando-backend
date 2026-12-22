package io.github.jvpgjava.teamgrando.season.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record SeasonSnapshot(
        UUID id,
        UUID seasonId,
        UUID studentId,
        String displayHandle,
        int denseRank,
        long points,
        String tierName,
        int levelSnapshot,
        long rewardGcAwarded,
        SeasonRewardPolicy rewardPolicySnapshot,
        int ruleVersionSnapshot,
        Instant createdAt) {

    public SeasonSnapshot {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(seasonId, "seasonId is required");
        Objects.requireNonNull(studentId, "studentId is required");
        Objects.requireNonNull(displayHandle, "displayHandle is required");
        Objects.requireNonNull(tierName, "tierName is required");
        Objects.requireNonNull(rewardPolicySnapshot, "rewardPolicySnapshot is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
    }
}
