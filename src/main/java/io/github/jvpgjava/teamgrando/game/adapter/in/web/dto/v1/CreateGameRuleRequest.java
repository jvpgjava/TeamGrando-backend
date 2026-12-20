package io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1;

import io.github.jvpgjava.teamgrando.game.domain.model.GameEventType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateGameRuleRequest(
        @NotNull GameEventType eventType,
        int xpDelta,
        int psDelta,
        int gcDelta,
        Integer dailyCap,
        @NotBlank @Size(max = 300) String description) {}
