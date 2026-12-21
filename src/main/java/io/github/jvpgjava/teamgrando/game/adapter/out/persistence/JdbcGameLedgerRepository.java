package io.github.jvpgjava.teamgrando.game.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.game.application.port.out.GameLedgerRepository;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameLedgerEntry;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGameLedgerRepository implements GameLedgerRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, student_id, asset_type, delta, source_type, source_id, rule_id,
                   rule_version, reversal_of_entry_id, actor_account_id, reason,
                   idempotency_key, effective_date, effective_at, created_at
            FROM game_ledger_entry
            """;

    private final JdbcClient jdbc;

    public JdbcGameLedgerRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<GameLedgerEntry> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public List<GameLedgerEntry> findOriginalAwardsBySource(
            UUID studentId, String sourceType, String sourceId) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE student_id = :studentId AND source_type = :sourceType"
                                + " AND source_id = :sourceId AND reversal_of_entry_id IS NULL"
                                + " AND delta > 0 ORDER BY created_at ASC")
                .param("studentId", studentId)
                .param("sourceType", sourceType)
                .param("sourceId", sourceId)
                .query(this::mapRow)
                .list();
    }

    @Override
    public boolean existsAward(
            UUID studentId,
            GameAssetType assetType,
            String sourceType,
            String sourceId,
            int ruleVersion) {
        Long count =
                jdbc.sql(
                                """
                                SELECT COUNT(*)
                                FROM game_ledger_entry
                                WHERE student_id = :studentId
                                  AND asset_type = :assetType
                                  AND source_type = :sourceType
                                  AND source_id = :sourceId
                                  AND rule_version = :ruleVersion
                                  AND reversal_of_entry_id IS NULL
                                """)
                        .param("studentId", studentId)
                        .param("assetType", assetType.name())
                        .param("sourceType", sourceType)
                        .param("sourceId", sourceId)
                        .param("ruleVersion", ruleVersion)
                        .query(Long.class)
                        .single();
        return count != null && count > 0;
    }

    @Override
    public long countDistinctAwardSourcesOnDate(
            UUID studentId, String sourceType, LocalDate effectiveDate) {
        Long count =
                jdbc.sql(
                                """
                                SELECT COUNT(DISTINCT source_id)
                                FROM game_ledger_entry
                                WHERE student_id = :studentId
                                  AND source_type = :sourceType
                                  AND effective_date = :effectiveDate
                                  AND reversal_of_entry_id IS NULL
                                """)
                        .param("studentId", studentId)
                        .param("sourceType", sourceType)
                        .param("effectiveDate", effectiveDate)
                        .query(Long.class)
                        .single();
        return count != null ? count : 0L;
    }

    @Override
    public Optional<GameLedgerEntry> findReversalBySourceAndIdempotencyKey(
            UUID sourceEntryId, UUID idempotencyKey) {
        return jdbc.sql(
                        BASE_SELECT
                                + " WHERE reversal_of_entry_id = :sourceEntryId AND"
                                + " idempotency_key = :idempotencyKey")
                .param("sourceEntryId", sourceEntryId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public long sumReversedPositiveAmount(UUID sourceEntryId) {
        Long sum =
                jdbc.sql(
                                """
                                SELECT COALESCE(SUM(-delta), 0)
                                FROM game_ledger_entry
                                WHERE reversal_of_entry_id = :sourceEntryId
                                """)
                        .param("sourceEntryId", sourceEntryId)
                        .query(Long.class)
                        .single();
        return sum != null ? sum : 0L;
    }

    @Override
    public Map<GameAssetType, Long> sumNetDeltaByAsset(UUID studentId) {
        Map<GameAssetType, Long> result = new EnumMap<>(GameAssetType.class);
        jdbc.sql(
                        """
                        SELECT asset_type, COALESCE(SUM(delta), 0) AS net_delta
                        FROM game_ledger_entry
                        WHERE student_id = :studentId
                        GROUP BY asset_type
                        """)
                .param("studentId", studentId)
                .query((rs, rowNum) -> {
                    result.put(
                            GameAssetType.valueOf(rs.getString("asset_type")),
                            rs.getLong("net_delta"));
                    return null;
                })
                .list();
        return result;
    }

    @Override
    public List<GameLedgerEntry> findPage(
            UUID studentId,
            GameAssetType assetType,
            Instant cursorEffectiveAt,
            UUID cursorId,
            int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(BASE_SELECT).append(" WHERE student_id = :studentId ");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("studentId", studentId);
        if (assetType != null) {
            sql.append(" AND asset_type = :assetType ");
            params.put("assetType", assetType.name());
        }
        if (cursorEffectiveAt != null && cursorId != null) {
            sql.append(
                    " AND (effective_at < :cursorEffectiveAt OR (effective_at = :cursorEffectiveAt"
                            + " AND id < :cursorId)) ");
            params.put("cursorEffectiveAt", toOffset(cursorEffectiveAt));
            params.put("cursorId", cursorId);
        }
        sql.append(" ORDER BY effective_at DESC, id DESC LIMIT :limit ");
        params.put("limit", limitPlusOne);

        return jdbc.sql(sql.toString()).params(params).query(this::mapRow).list();
    }

    @Override
    public GameLedgerEntry insert(GameLedgerEntry entry) {
        jdbc.sql(
                        """
                        INSERT INTO game_ledger_entry (
                            id, student_id, asset_type, delta, source_type, source_id, rule_id,
                            rule_version, reversal_of_entry_id, actor_account_id, reason,
                            idempotency_key, effective_date, effective_at, created_at
                        ) VALUES (
                            :id, :studentId, :assetType, :delta, :sourceType, :sourceId, :ruleId,
                            :ruleVersion, :reversalOfEntryId, :actorAccountId, :reason,
                            :idempotencyKey, :effectiveDate, :effectiveAt, :createdAt
                        )
                        """)
                .param("id", entry.id())
                .param("studentId", entry.studentId())
                .param("assetType", entry.assetType().name())
                .param("delta", entry.delta())
                .param("sourceType", entry.sourceType())
                .param("sourceId", entry.sourceId())
                .param("ruleId", entry.ruleId())
                .param("ruleVersion", entry.ruleVersion())
                .param("reversalOfEntryId", entry.reversalOfEntryId())
                .param("actorAccountId", entry.actorAccountId())
                .param("reason", entry.reason())
                .param("idempotencyKey", entry.idempotencyKey())
                .param("effectiveDate", entry.effectiveDate())
                .param("effectiveAt", toOffset(entry.effectiveAt()))
                .param("createdAt", toOffset(entry.createdAt()))
                .update();
        return entry;
    }

    private GameLedgerEntry mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new GameLedgerEntry(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                GameAssetType.valueOf(rs.getString("asset_type")),
                rs.getLong("delta"),
                rs.getString("source_type"),
                rs.getString("source_id"),
                rs.getObject("rule_id", UUID.class),
                rs.getInt("rule_version"),
                rs.getObject("reversal_of_entry_id", UUID.class),
                rs.getObject("actor_account_id", UUID.class),
                rs.getString("reason"),
                rs.getObject("idempotency_key", UUID.class),
                rs.getObject("effective_date", LocalDate.class),
                rs.getObject("effective_at", OffsetDateTime.class).toInstant(),
                rs.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
