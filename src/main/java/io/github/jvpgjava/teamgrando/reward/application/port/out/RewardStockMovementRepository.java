package io.github.jvpgjava.teamgrando.reward.application.port.out;

import io.github.jvpgjava.teamgrando.reward.domain.model.RewardStockMovement;
import java.util.UUID;

public interface RewardStockMovementRepository {

    RewardStockMovement insert(RewardStockMovement movement);

    StockMovementTotals sumMovementsByProduct(UUID productId);

    record StockMovementTotals(int sumDeltaAvailable, int sumDeltaReserved) {}
}
