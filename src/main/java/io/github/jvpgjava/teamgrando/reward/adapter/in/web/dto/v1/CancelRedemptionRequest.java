package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Size;

public record CancelRedemptionRequest(@Size(max = 500) String reason) {}
