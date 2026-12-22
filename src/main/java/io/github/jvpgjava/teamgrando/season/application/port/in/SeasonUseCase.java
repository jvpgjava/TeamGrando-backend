package io.github.jvpgjava.teamgrando.season.application.port.in;

import io.github.jvpgjava.teamgrando.season.domain.model.SeasonParticipation;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonPeriod;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonRewardPolicy;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonStatus;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface SeasonUseCase {

    List<SeasonPeriod> listSeasons();

    List<SeasonPeriod> listAdminSeasons(Actor actor);

    SeasonPeriod createSeason(CreateSeasonCommand command);

    SeasonPeriod updateSeason(UpdateSeasonCommand command);

    SeasonParticipation optIn(OptInCommand command);

    void optOut(OptOutCommand command);

    MySeasonStatusView getMySeasonStatus(UUID studentId, UUID seasonId);

    RankingPageResult getRanking(RankingQuery query);

    CloseSeasonResult closeSeason(CloseSeasonCommand command);

    void applySeasonalPointsEvent(SeasonalPointsEventCommand command);

    int processScheduledLifecycleTransitions();

    record Actor(UUID actorId, Set<String> roles, boolean mfaEnrollmentRequired) {}

    record TierInput(int ordinal, String name, long minScore, long rewardGc) {}

    record CreateSeasonCommand(
            Actor actor,
            String code,
            String title,
            Instant startAt,
            Instant endAt,
            String timezone,
            int reviewWindowHours,
            int ruleVersion,
            SeasonRewardPolicy rewardPolicy,
            List<TierInput> tiers,
            String traceId) {}

    record UpdateSeasonCommand(
            Actor actor,
            UUID seasonId,
            String title,
            Instant startAt,
            Instant endAt,
            String timezone,
            Integer reviewWindowHours,
            Integer ruleVersion,
            SeasonRewardPolicy rewardPolicy,
            List<TierInput> tiers,
            SeasonStatus status,
            long expectedVersion,
            String traceId) {}

    record OptInCommand(UUID studentId, UUID seasonId, String displayHandle, String traceId) {}

    record OptOutCommand(UUID studentId, UUID seasonId, String traceId) {}

    record MySeasonStatusView(
            SeasonPeriod season,
            boolean optedIn,
            String displayHandle,
            long points,
            int level,
            String tierName,
            String nextTierName,
            Long nextTierMinScore,
            Integer denseRank,
            Long rewardGcAwarded) {}

    record RankingQuery(UUID seasonId, String cursor, int limit) {}

    record RankingEntryView(
            int denseRank,
            UUID studentId,
            String displayHandle,
            int level,
            String tierName,
            long points) {}

    record RankingPageResult(
            UUID seasonId,
            SeasonStatus status,
            boolean snapshotFrozen,
            List<RankingEntryView> items,
            String nextCursor,
            boolean hasMore) {}

    record CloseSeasonCommand(
            Actor actor,
            UUID seasonId,
            UUID idempotencyKey,
            boolean forceBeforeReviewWindowEnd,
            String traceId) {}

    record CloseSeasonResult(
            SeasonPeriod season,
            long snapshotCount,
            long rewardsGrantedCount,
            boolean idempotentReplay) {}

    record SeasonalPointsEventCommand(
            UUID studentId, UUID ledgerEntryId, long delta, Instant occurredAt, String traceId) {}
}
