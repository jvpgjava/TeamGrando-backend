package io.github.jvpgjava.teamgrando.game.domain.model;

import java.util.ArrayList;
import java.util.List;

public final class LevelPolicy {

    public static final int POLICY_VERSION = 1;
    public static final int DEFAULT_DISPLAY_MAX_LEVEL = 20;
    public static final long BASE_MULTIPLIER = 100L;

    private LevelPolicy() {}

    public static long minXpForLevel(int level) {
        if (level <= 1) {
            return 0L;
        }
        long nMinusOne = level - 1L;
        return BASE_MULTIPLIER * nMinusOne * nMinusOne;
    }

    public static int levelForNetXp(long netXp) {
        if (netXp <= 0L) {
            return 1;
        }
        long root = (long) Math.floor(Math.sqrt((double) netXp / BASE_MULTIPLIER));
        int level = (int) root + 1;
        while (minXpForLevel(level + 1) <= netXp) {
            level++;
        }
        while (level > 1 && minXpForLevel(level) > netXp) {
            level--;
        }
        return level;
    }

    public static List<LevelThreshold> thresholds(int maxLevel, int levelUpBonusGc) {
        int clamped = Math.max(1, Math.min(maxLevel, 50));
        List<LevelThreshold> list = new ArrayList<>(clamped);
        for (int lvl = 1; lvl <= clamped; lvl++) {
            long minXp = minXpForLevel(lvl);
            Long nextXp = lvl < clamped ? minXpForLevel(lvl + 1) : null;
            int bonus = lvl == 1 ? 0 : Math.max(0, levelUpBonusGc);
            list.add(new LevelThreshold(lvl, minXp, nextXp, bonus));
        }
        return List.copyOf(list);
    }

    public record LevelThreshold(int level, long minXp, Long nextLevelXp, int levelUpBonusGc) {}
}
