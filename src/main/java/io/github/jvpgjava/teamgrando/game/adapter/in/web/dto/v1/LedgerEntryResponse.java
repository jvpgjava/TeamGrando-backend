package io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record LedgerEntryResponse(
        UUID id,
        String assetType,
        long delta,
        String sourceType,
        String sourceId,
        int ruleVersion,
        UUID reversalOfEntryId,
        String reason,
        LocalDate effectiveDate,
        Instant effectiveAt,
        Instant createdAt) {}
