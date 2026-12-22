package io.github.jvpgjava.teamgrando.reward.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.reward.application.port.out.RewardStockMovementRepository;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardStockMovement;
import java.sql.Timestamp;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcRewardStockMovementRepository implements RewardStockMovementRepository {

    private final JdbcClient jdbc;

    public JdbcRewardStockMovementRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public RewardStockMovement insert(RewardStockMovement movement) {
        jdbc.sql(
                        """
                        INSERT INTO reward_stock_movement (
                            id, product_id, redemption_id, movement_type,
                            delta_available, delta_reserved, actor_id, reason, created_at
                        ) VALUES (
                            :id, :productId, :redemptionId, :movementType,
                            :deltaAvailable, :deltaReserved, :actorId, :reason, :createdAt
                        )
                        """)
                .param("id", movement.id())
                .param("productId", movement.productId())
                .param("redemptionId", movement.redemptionId())
                .param("movementType", movement.movementType().name())
                .param("deltaAvailable", movement.deltaAvailable())
                .param("deltaReserved", movement.deltaReserved())
                .param("actorId", movement.actorId())
                .param("reason", movement.reason())
                .param("createdAt", Timestamp.from(movement.createdAt()))
                .update();
        return movement;
    }

    @Override
    public StockMovementTotals sumMovementsByProduct(UUID productId) {
        return jdbc.sql(
                        """
                        SELECT COALESCE(SUM(delta_available), 0) AS sum_avail,
                               COALESCE(SUM(delta_reserved), 0) AS sum_res
                        FROM reward_stock_movement
                        WHERE product_id = :productId
                        """)
                .param("productId", productId)
                .query((rs, rowNum) ->
                        new StockMovementTotals(rs.getInt("sum_avail"), rs.getInt("sum_res")))
                .single();
    }
}
