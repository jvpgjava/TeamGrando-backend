package io.github.jvpgjava.teamgrando.season.application.port.out;

import io.github.jvpgjava.teamgrando.season.domain.model.SeasonScore;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeasonScoreRepository {

    Optional<SeasonScore> findBySeasonAndStudent(UUID seasonId, UUID studentId);

    SeasonScore ensureAndLock(UUID seasonId, UUID studentId, Instant now);

    SeasonScore update(SeasonScore score);

    boolean recordScoreEventIfAbsent(
            UUID seasonId,
            UUID studentId,
            UUID ledgerEntryId,
            long delta,
            Instant occurredAt,
            boolean postCloseAdjustment,
            Instant now);

    List<RankedParticipantRow> findAllOptedInOrdered(UUID seasonId);

    List<RankedParticipantRow> findOptedInRankingPage(
            UUID seasonId, Long cursorPoints, UUID cursorStudentId, int limitPlusOne);

    int countDistinctHigherScores(UUID seasonId, long points);

    record RankedParticipantRow(UUID studentId, String displayHandle, long points) {}
}
