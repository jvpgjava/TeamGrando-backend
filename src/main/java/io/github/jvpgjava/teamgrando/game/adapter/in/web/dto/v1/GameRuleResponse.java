package io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record GameRuleResponse(
        UUID id,
        String eventType,
        int versionNumber,
        String status,
        int xpDelta,
        int psDelta,
        int gcDelta,
        Integer dailyCap,
        Instant activeFrom,
        String description,
        Instant createdAt,
        Instant activatedAt) {}
