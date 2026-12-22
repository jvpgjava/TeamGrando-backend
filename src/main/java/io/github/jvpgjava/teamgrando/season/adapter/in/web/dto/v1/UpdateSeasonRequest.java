package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.season.domain.model.SeasonRewardPolicy;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public record UpdateSeasonRequest(
        @Size(max = 160) String title,
        Instant startAt,
        Instant endAt,
        @Size(max = 64) String timezone,
        @Min(0) Integer reviewWindowHours,
        @Min(1) Integer ruleVersion,
        SeasonRewardPolicy rewardPolicy,
        List<@Valid RankTierRequest> tiers,
        SeasonStatus status) {}
