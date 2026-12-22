package io.github.jvpgjava.teamgrando.game.application.port.in;

import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameEventType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameLedgerEntry;
import io.github.jvpgjava.teamgrando.game.domain.model.GameRule;
import io.github.jvpgjava.teamgrando.game.domain.model.LevelPolicy;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface GameEconomyUseCase {

    WalletView getMyWallet(UUID studentId);

    LedgerPageResult getMyLedger(ListLedgerQuery query);

    LevelsCatalogView getLevelsCatalog();

    List<GameRule> listRules(AdminActor actor);

    GameRule createRule(CreateRuleCommand command);

    GameRule activateRule(ActivateRuleCommand command);

    ReversalResult createReversal(CreateReversalCommand command);

    AwardResult awardForEvent(AwardEventCommand command);

    int reverseAwardsBySource(ReverseBySourceCommand command);

    ReconciliationReport reconcileBalances(UUID studentId);

    boolean awardSeasonCloseGc(AwardSeasonCloseGcCommand command);

    void reserveGc(UUID studentId, long amount);

    void releaseReservedGc(UUID studentId, long amount);

    void consumeReservedGc(
            UUID studentId, long amount, UUID redemptionId, String reason, String traceId);

    record AdminActor(UUID actorId, Set<String> roles, boolean mfaEnrollmentRequired) {}

    record WalletView(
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

    record ListLedgerQuery(UUID studentId, GameAssetType assetType, String cursor, int limit) {}

    record LedgerPageResult(List<GameLedgerEntry> items, String nextCursor, boolean hasMore) {}

    record LevelsCatalogView(
            int policyVersion,
            int levelUpBonusGc,
            boolean rewardsEnabled,
            boolean cashPrizesEnabled,
            List<LevelPolicy.LevelThreshold> levels) {}

    record CreateRuleCommand(
            AdminActor actor,
            GameEventType eventType,
            int xpDelta,
            int psDelta,
            int gcDelta,
            Integer dailyCap,
            String description,
            String traceId) {}

    record ActivateRuleCommand(
            AdminActor actor,
            UUID ruleId,
            Instant activeFrom,
            UUID idempotencyKey,
            String traceId) {}

    record CreateReversalCommand(
            AdminActor actor,
            UUID sourceEntryId,
            long amount,
            String reason,
            UUID idempotencyKey,
            String traceId) {}

    record ReversalResult(
            GameLedgerEntry reversalEntry,
            int previousLevel,
            int currentLevel,
            long availableBalance,
            long debtBalance) {}

    record AwardEventCommand(
            UUID studentId,
            GameEventType eventType,
            String sourceId,
            Instant occurredAt,
            String traceId) {}

    record AwardResult(
            boolean applied,
            int entriesCreated,
            int currentLevel,
            int levelUpBonusesAwarded,
            String skippedReason) {}

    record ReverseBySourceCommand(
            UUID studentId,
            String sourceType,
            String sourceId,
            UUID actorId,
            String reason,
            UUID idempotencyKey,
            String traceId) {}

    record AwardSeasonCloseGcCommand(
            UUID studentId,
            UUID seasonId,
            int ruleVersion,
            long gcAmount,
            String tierName,
            Instant closedAt,
            String traceId) {}

    record ReconciliationReport(
            UUID studentId,
            boolean balanced,
            long xpProjected,
            long xpLedger,
            long gcProjectedNet,
            long gcLedgerNet,
            long psProjected,
            long psLedger) {}
}
