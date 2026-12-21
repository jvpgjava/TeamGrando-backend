package io.github.jvpgjava.teamgrando.game.application.port.out;

import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameLedgerEntry;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface GameLedgerRepository {

    Optional<GameLedgerEntry> findById(UUID id);

    List<GameLedgerEntry> findOriginalAwardsBySource(
            UUID studentId, String sourceType, String sourceId);

    boolean existsAward(
            UUID studentId,
            GameAssetType assetType,
            String sourceType,
            String sourceId,
            int ruleVersion);

    long countDistinctAwardSourcesOnDate(
            UUID studentId, String sourceType, LocalDate effectiveDate);

    Optional<GameLedgerEntry> findReversalBySourceAndIdempotencyKey(
            UUID sourceEntryId, UUID idempotencyKey);

    long sumReversedPositiveAmount(UUID sourceEntryId);

    Map<GameAssetType, Long> sumNetDeltaByAsset(UUID studentId);

    List<GameLedgerEntry> findPage(
            UUID studentId,
            GameAssetType assetType,
            Instant cursorEffectiveAt,
            UUID cursorId,
            int limitPlusOne);

    GameLedgerEntry insert(GameLedgerEntry entry);
}
