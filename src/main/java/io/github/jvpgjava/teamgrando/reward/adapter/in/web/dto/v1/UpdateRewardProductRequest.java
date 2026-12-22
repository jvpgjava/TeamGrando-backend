package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public record UpdateRewardProductRequest(
        @Size(max = 160) String title,
        @Size(max = 1000) String description,
        @Min(1) Long priceGc,
        @Min(0) Integer stockAvailable,
        @Min(1) Integer perStudentLimit,
        Boolean clearPerStudentLimit,
        @Size(max = 32) String policyVersion,
        RewardProductStatus status,
        Instant validFrom,
        Instant validTo) {}
