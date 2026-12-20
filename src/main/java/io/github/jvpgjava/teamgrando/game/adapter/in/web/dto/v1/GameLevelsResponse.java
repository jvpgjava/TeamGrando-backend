package io.github.jvpgjava.teamgrando.game.adapter.in.web.dto.v1;

import java.util.List;

public record GameLevelsResponse(
        int policyVersion,
        int levelUpBonusGc,
        boolean rewardsEnabled,
        boolean cashPrizesEnabled,
        List<LevelThresholdItem> levels) {

    public record LevelThresholdItem(int level, long minXp, Long nextLevelXp, int levelUpBonusGc) {}
}
