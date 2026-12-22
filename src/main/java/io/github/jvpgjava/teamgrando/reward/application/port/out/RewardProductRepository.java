package io.github.jvpgjava.teamgrando.reward.application.port.out;

import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProduct;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RewardProductRepository {

    List<RewardProduct> findAll();

    List<RewardProduct> findActiveAt(Instant now);

    Optional<RewardProduct> findById(UUID id);

    Optional<RewardProduct> findByIdForUpdate(UUID id);

    boolean existsByCode(String code);

    RewardProduct insert(RewardProduct product);

    RewardProduct updateCheckingVersion(RewardProduct product, long expectedVersion);

    RewardProduct updateLocked(RewardProduct product);
}
