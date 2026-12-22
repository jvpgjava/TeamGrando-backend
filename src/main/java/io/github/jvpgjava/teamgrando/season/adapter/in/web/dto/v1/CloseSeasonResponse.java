package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

public record CloseSeasonResponse(
        SeasonResponse season,
        long snapshotCount,
        long rewardsGrantedCount,
        boolean idempotentReplay) {}
