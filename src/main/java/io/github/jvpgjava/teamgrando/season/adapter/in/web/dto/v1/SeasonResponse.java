package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SeasonResponse(
        UUID id,
        String code,
        String title,
        Instant startAt,
        Instant endAt,
        String timezone,
        int reviewWindowHours,
        Instant reviewWindowEndsAt,
        int ruleVersion,
        String rewardPolicy,
        String status,
        Instant closedAt,
        Instant createdAt,
        long version,
        List<RankTierResponse> tiers) {}
