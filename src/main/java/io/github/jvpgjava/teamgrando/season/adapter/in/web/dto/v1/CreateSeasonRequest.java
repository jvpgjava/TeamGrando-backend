package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.season.domain.model.SeasonRewardPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public record CreateSeasonRequest(
        @NotBlank @Size(max = 64) String code,
        @NotBlank @Size(max = 160) String title,
        @NotNull Instant startAt,
        @NotNull Instant endAt,
        @NotBlank @Size(max = 64) String timezone,
        @Min(0) Integer reviewWindowHours,
        @Min(1) Integer ruleVersion,
        SeasonRewardPolicy rewardPolicy,
        List<@Valid RankTierRequest> tiers) {}
