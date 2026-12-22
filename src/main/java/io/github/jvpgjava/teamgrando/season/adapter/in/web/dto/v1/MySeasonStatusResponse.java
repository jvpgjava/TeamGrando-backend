package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import java.util.UUID;

public record MySeasonStatusResponse(
        UUID seasonId,
        String seasonCode,
        String seasonTitle,
        String seasonStatus,
        boolean optedIn,
        String displayHandle,
        long points,
        int level,
        String tierName,
        String nextTierName,
        Long nextTierMinScore,
        Integer denseRank,
        Long rewardGcAwarded) {}
