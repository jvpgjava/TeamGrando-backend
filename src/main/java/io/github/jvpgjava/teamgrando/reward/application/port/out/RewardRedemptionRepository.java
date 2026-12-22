package io.github.jvpgjava.teamgrando.reward.application.port.out;

import io.github.jvpgjava.teamgrando.reward.domain.model.RedemptionStatus;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardRedemption;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RewardRedemptionRepository {

    Optional<RewardRedemption> findById(UUID id);

    Optional<RewardRedemption> findByIdForUpdate(UUID id);

    Optional<RewardRedemption> findByStudentAndIdempotencyKey(UUID studentId, UUID idempotencyKey);

    long countActiveOrFulfilledQuantityForStudentProduct(UUID studentId, UUID productId);

    List<RewardRedemption> findByStudentPage(
            UUID studentId, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne);

    List<RewardRedemption> findAdminPage(
            RedemptionStatus status, Instant cursorCreatedAt, UUID cursorId, int limitPlusOne);

    RewardRedemption insert(RewardRedemption redemption);

    RewardRedemption update(RewardRedemption redemption);
}
