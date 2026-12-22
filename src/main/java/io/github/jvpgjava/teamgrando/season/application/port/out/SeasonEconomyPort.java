package io.github.jvpgjava.teamgrando.season.application.port.out;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface SeasonEconomyPort {

    boolean rewardsEnabled();

    int resolveStudentLevel(UUID studentId);

    Map<UUID, Integer> resolveStudentLevels(Set<UUID> studentIds);

    boolean awardSeasonCloseGc(
            UUID studentId,
            UUID seasonId,
            int ruleVersion,
            long gcAmount,
            String tierName,
            Instant closedAt,
            String traceId);
}
