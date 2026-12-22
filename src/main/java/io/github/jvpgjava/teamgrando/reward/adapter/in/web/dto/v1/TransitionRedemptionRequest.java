package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.reward.domain.model.RedemptionStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TransitionRedemptionRequest(
        @NotNull RedemptionStatus targetStatus,
        @Size(max = 500) String reason,
        @Size(max = 120) String fulfillmentRef) {}
