package io.github.jvpgjava.teamgrando.season.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RankTierRequest(
        @Min(1) int ordinal,
        @NotBlank @Size(max = 80) String name,
        @Min(0) long minScore,
        @Min(0) long rewardGc) {}
