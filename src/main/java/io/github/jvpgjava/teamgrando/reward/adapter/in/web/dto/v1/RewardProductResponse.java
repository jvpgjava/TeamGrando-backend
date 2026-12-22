package io.github.jvpgjava.teamgrando.reward.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record RewardProductResponse(
        UUID id,
        String code,
        String title,
        String description,
        String kind,
        long priceGc,
        int stockAvailable,
        int stockReserved,
        Integer perStudentLimit,
        String policyVersion,
        String status,
        Instant validFrom,
        Instant validTo,
        Instant createdAt,
        Instant updatedAt,
        long version) {}
