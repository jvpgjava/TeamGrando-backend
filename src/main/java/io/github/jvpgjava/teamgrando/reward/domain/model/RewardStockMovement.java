package io.github.jvpgjava.teamgrando.reward.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record RewardStockMovement(
        UUID id,
        UUID productId,
        UUID redemptionId,
        StockMovementType movementType,
        int deltaAvailable,
        int deltaReserved,
        UUID actorId,
        String reason,
        Instant createdAt) {

    public RewardStockMovement {
        Objects.requireNonNull(id, "id is required");
        Objects.requireNonNull(productId, "productId is required");
        Objects.requireNonNull(movementType, "movementType is required");
        Objects.requireNonNull(reason, "reason is required");
        Objects.requireNonNull(createdAt, "createdAt is required");
    }
}
