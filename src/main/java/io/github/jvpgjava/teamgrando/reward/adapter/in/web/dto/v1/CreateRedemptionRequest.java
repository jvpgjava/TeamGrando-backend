package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateRedemptionRequest(@NotNull UUID productId, @Min(1) Integer quantity) {}
