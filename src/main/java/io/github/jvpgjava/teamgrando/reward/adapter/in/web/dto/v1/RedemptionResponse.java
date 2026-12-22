package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record RedemptionResponse(
        UUID id,
        UUID studentId,
        UUID productId,
        String productCode,
        String productTitle,
        String productKind,
        String policyVersion,
        int quantity,
        long unitPriceGc,
        long totalCostGc,
        String status,
        String decisionReason,
        String fulfillmentRefMasked,
        UUID decidedBy,
        Instant createdAt,
        Instant updatedAt,
        Instant decidedAt,
        Instant fulfilledAt,
        long version) {}
