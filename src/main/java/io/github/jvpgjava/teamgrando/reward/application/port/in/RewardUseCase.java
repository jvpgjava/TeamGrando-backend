package io.github.jvpgjava.teamgrando.reward.application.port.in;

import io.github.jvpgjava.teamgrando.reward.domain.model.RedemptionStatus;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProduct;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductKind;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardProductStatus;
import io.github.jvpgjava.teamgrando.reward.domain.model.RewardRedemption;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface RewardUseCase {

    CatalogView listPublicRewards();

    List<RewardProduct> listAdminRewards(Actor actor);

    RewardProduct createProduct(CreateProductCommand command);

    RewardProduct updateProduct(UpdateProductCommand command);

    RewardRedemption requestRedemption(RequestRedemptionCommand command);

    RedemptionPageResult listMyRedemptions(ListMyRedemptionsQuery query);

    RewardRedemption getMyRedemption(UUID studentId, UUID redemptionId);

    RewardRedemption cancelMyRedemption(CancelRedemptionCommand command);

    RedemptionPageResult listAdminRedemptions(ListAdminRedemptionsQuery query);

    RewardRedemption transitionRedemption(TransitionRedemptionCommand command);

    StockReconciliationReport reconcileProductStock(UUID productId);

    record Actor(UUID actorId, Set<String> roles, boolean mfaEnrollmentRequired) {}

    record CatalogView(
            boolean rewardsEnabled, boolean cashPrizesEnabled, List<RewardProduct> items) {}

    record CreateProductCommand(
            Actor actor,
            String code,
            String title,
            String description,
            RewardProductKind kind,
            long priceGc,
            int stockAvailable,
            Integer perStudentLimit,
            String policyVersion,
            RewardProductStatus status,
            Instant validFrom,
            Instant validTo,
            String traceId) {}

    record UpdateProductCommand(
            Actor actor,
            UUID productId,
            String title,
            String description,
            Long priceGc,
            Integer stockAvailable,
            Integer perStudentLimit,
            boolean clearPerStudentLimit,
            String policyVersion,
            RewardProductStatus status,
            Instant validFrom,
            Instant validTo,
            long expectedVersion,
            String traceId) {}

    record RequestRedemptionCommand(
            UUID studentId, UUID productId, int quantity, UUID idempotencyKey, String traceId) {}

    record ListMyRedemptionsQuery(UUID studentId, String cursor, int limit) {}

    record ListAdminRedemptionsQuery(
            Actor actor, RedemptionStatus status, String cursor, int limit) {}

    record RedemptionPageResult(List<RewardRedemption> items, String nextCursor, boolean hasMore) {}

    record CancelRedemptionCommand(
            UUID studentId,
            UUID redemptionId,
            String reason,
            UUID idempotencyKey,
            String traceId) {}

    record TransitionRedemptionCommand(
            Actor actor,
            UUID redemptionId,
            RedemptionStatus targetStatus,
            String reason,
            String fulfillmentRef,
            UUID idempotencyKey,
            String traceId) {}

    record StockReconciliationReport(
            UUID productId,
            boolean balanced,
            int projectedAvailable,
            int ledgerAvailable,
            int projectedReserved,
            int ledgerReserved) {}
}
