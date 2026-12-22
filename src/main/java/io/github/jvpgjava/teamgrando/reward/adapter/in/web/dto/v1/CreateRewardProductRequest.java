package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductKind;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record CreateRewardProductRequest(
        @NotBlank @Size(max = 64) String code,
        @NotBlank @Size(max = 160) String title,
        @NotBlank @Size(max = 1000) String description,
        @NotNull RewardProductKind kind,
        @NotNull @Min(1) Long priceGc,
        @NotNull @Min(0) Integer stockAvailable,
        @Min(1) Integer perStudentLimit,
        @NotBlank @Size(max = 32) String policyVersion,
        RewardProductStatus status,
        Instant validFrom,
        Instant validTo) {}
