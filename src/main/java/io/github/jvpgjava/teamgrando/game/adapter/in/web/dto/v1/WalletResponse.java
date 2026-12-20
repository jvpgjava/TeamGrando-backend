package io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1;

import java.util.UUID;

public record WalletResponse(
        UUID studentId,
        long xp,
        int level,
        int highestLevelAchieved,
        long currentLevelMinXp,
        long nextLevelMinXp,
        long availableGc,
        long reservedGc,
        long debtGc,
        long seasonalPoints,
        boolean rewardsEnabled,
        boolean cashPrizesEnabled) {}
