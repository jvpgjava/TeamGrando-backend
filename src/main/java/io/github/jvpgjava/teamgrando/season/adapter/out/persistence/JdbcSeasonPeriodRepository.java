package io.github.jvpgjava.teamgrando.season.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonPeriodRepository;
import io.github.jvpgjava.teamgrando.season.domain.exception.SeasonException;
import io.github.jvpgjava.teamgrando.season.domain.model.RankTier;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonPeriod;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonRewardPolicy;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSeasonPeriodRepository implements SeasonPeriodRepository {

    private final JdbcClient jdbc;

    public JdbcSeasonPeriodRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<SeasonPeriod> findAll() {
        List<PeriodHeader> headers =
                jdbc.sql("SELECT * FROM season_period ORDER BY start_at DESC, id DESC")
                        .query(JdbcSeasonPeriodRepository::mapHeader)
                        .list();
        return hydrateAll(headers);
    }

    @Override
    public Optional<SeasonPeriod> findById(UUID id) {
        return jdbc.sql("SELECT * FROM season_period WHERE id = :id")
                .param("id", id)
                .query(JdbcSeasonPeriodRepository::mapHeader)
                .optional()
                .map(h -> h.toDomain(loadTiers(h.id())));
    }

    @Override
    public Optional<SeasonPeriod> findByIdForUpdate(UUID id) {
        return jdbc.sql("SELECT * FROM season_period WHERE id = :id FOR UPDATE")
                .param("id", id)
                .query(JdbcSeasonPeriodRepository::mapHeader)
                .optional()
                .map(h -> h.toDomain(loadTiers(h.id())));
    }

    @Override
    public Optional<SeasonPeriod> findContainingOccurrence(Instant occurredAt) {
        return jdbc.sql(
                        """
                        SELECT * FROM season_period
                        WHERE start_at <= :at AND :at < end_at
                        ORDER BY start_at DESC
                        LIMIT 1
                        """)
                .param("at", Timestamp.from(occurredAt))
                .query(JdbcSeasonPeriodRepository::mapHeader)
                .optional()
                .map(h -> h.toDomain(loadTiers(h.id())));
    }

    @Override
    public boolean existsByCode(String code) {
        Long cnt =
                jdbc.sql("SELECT COUNT(*) FROM season_period WHERE code = :code")
                        .param("code", code)
                        .query(Long.class)
                        .single();
        return cnt != null && cnt > 0;
    }

    @Override
    public boolean existsOverlapping(Instant startAt, Instant endAt, UUID excludeSeasonId) {
        String sql =
                excludeSeasonId == null
                        ? "SELECT COUNT(*) FROM season_period WHERE start_at < :endAt AND end_at >"
                                + " :startAt"
                        : "SELECT COUNT(*) FROM season_period WHERE id <> :excludeId AND start_at <"
                                + " :endAt AND end_at > :startAt";
        JdbcClient.StatementSpec spec =
                jdbc.sql(sql)
                        .param("startAt", Timestamp.from(startAt))
                        .param("endAt", Timestamp.from(endAt));
        if (excludeSeasonId != null) {
            spec = spec.param("excludeId", excludeSeasonId);
        }
        Long cnt = spec.query(Long.class).single();
        return cnt != null && cnt > 0;
    }

    @Override
    public SeasonPeriod insert(SeasonPeriod period) {
        jdbc.sql(
                        """
                        INSERT INTO season_period (
                            id, code, title, start_at, end_at, timezone, review_window_hours,
                            rule_version, reward_policy, status, close_idempotency_key,
                            closing_started_at, closed_at, created_by, created_at, updated_at,
                            version
                        ) VALUES (
                            :id, :code, :title, :startAt, :endAt, :timezone, :reviewWindowHours,
                            :ruleVersion, :rewardPolicy, :status, :closeIdem,
                            :closingStartedAt, :closedAt, :createdBy, :createdAt, :updatedAt,
                            :version
                        )
                        """)
                .param("id", period.id())
                .param("code", period.code())
                .param("title", period.title())
                .param("startAt", Timestamp.from(period.startAt()))
                .param("endAt", Timestamp.from(period.endAt()))
                .param("timezone", period.timezone())
                .param("reviewWindowHours", period.reviewWindowHours())
                .param("ruleVersion", period.ruleVersion())
                .param("rewardPolicy", period.rewardPolicy().name())
                .param("status", period.status().name())
                .param("closeIdem", period.closeIdempotencyKey())
                .param(
                        "closingStartedAt",
                        period.closingStartedAt() != null
                                ? Timestamp.from(period.closingStartedAt())
                                : null)
                .param(
                        "closedAt",
                        period.closedAt() != null ? Timestamp.from(period.closedAt()) : null)
                .param("createdBy", period.createdBy())
                .param("createdAt", Timestamp.from(period.createdAt()))
                .param("updatedAt", Timestamp.from(period.updatedAt()))
                .param("version", period.version())
                .update();
        replaceTiers(period.id(), period.tiers());
        return period;
    }

    @Override
    public SeasonPeriod updateCheckingVersion(SeasonPeriod period, long expectedVersion) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE season_period
                                SET title = :title,
                                    start_at = :startAt,
                                    end_at = :endAt,
                                    timezone = :timezone,
                                    review_window_hours = :reviewWindowHours,
                                    rule_version = :ruleVersion,
                                    reward_policy = :rewardPolicy,
                                    status = :status,
                                    close_idempotency_key = :closeIdem,
                                    closing_started_at = :closingStartedAt,
                                    closed_at = :closedAt,
                                    updated_at = :updatedAt,
                                    version = version + 1
                                WHERE id = :id AND version = :expectedVersion
                                """)
                        .param("id", period.id())
                        .param("expectedVersion", expectedVersion)
                        .param("title", period.title())
                        .param("startAt", Timestamp.from(period.startAt()))
                        .param("endAt", Timestamp.from(period.endAt()))
                        .param("timezone", period.timezone())
                        .param("reviewWindowHours", period.reviewWindowHours())
                        .param("ruleVersion", period.ruleVersion())
                        .param("rewardPolicy", period.rewardPolicy().name())
                        .param("status", period.status().name())
                        .param("closeIdem", period.closeIdempotencyKey())
                        .param(
                                "closingStartedAt",
                                period.closingStartedAt() != null
                                        ? Timestamp.from(period.closingStartedAt())
                                        : null)
                        .param(
                                "closedAt",
                                period.closedAt() != null
                                        ? Timestamp.from(period.closedAt())
                                        : null)
                        .param("updatedAt", Timestamp.from(period.updatedAt()))
                        .update();
        if (updated == 0) {
            throw new SeasonException(
                    ErrorCode.STALE_VERSION,
                    "Versão da temporada desatualizada. Recarregue antes de salvar.");
        }
        replaceTiers(period.id(), period.tiers());
        period.setVersion(expectedVersion + 1);
        return period;
    }

    @Override
    public SeasonPeriod updateLocked(SeasonPeriod period) {
        jdbc.sql(
                        """
                        UPDATE season_period
                        SET status = :status,
                            close_idempotency_key = :closeIdem,
                            closing_started_at = :closingStartedAt,
                            closed_at = :closedAt,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE id = :id
                        """)
                .param("id", period.id())
                .param("status", period.status().name())
                .param("closeIdem", period.closeIdempotencyKey())
                .param(
                        "closingStartedAt",
                        period.closingStartedAt() != null
                                ? Timestamp.from(period.closingStartedAt())
                                : null)
                .param(
                        "closedAt",
                        period.closedAt() != null ? Timestamp.from(period.closedAt()) : null)
                .param("updatedAt", Timestamp.from(period.updatedAt()))
                .update();
        period.setVersion(period.version() + 1);
        return period;
    }

    private void replaceTiers(UUID seasonId, List<RankTier> tiers) {
        jdbc.sql("DELETE FROM season_rank_tier WHERE season_id = :seasonId")
                .param("seasonId", seasonId)
                .update();
        for (RankTier tier : tiers) {
            jdbc.sql(
                            """
                            INSERT INTO season_rank_tier (
                                id, season_id, ordinal, name, min_score, reward_gc
                            ) VALUES (
                                :id, :seasonId, :ordinal, :name, :minScore, :rewardGc
                            )
                            """)
                    .param("id", tier.id())
                    .param("seasonId", seasonId)
                    .param("ordinal", tier.ordinal())
                    .param("name", tier.name())
                    .param("minScore", tier.minScore())
                    .param("rewardGc", tier.rewardGc())
                    .update();
        }
    }

    private List<RankTier> loadTiers(UUID seasonId) {
        return jdbc.sql(
                        "SELECT * FROM season_rank_tier WHERE season_id = :seasonId ORDER BY"
                                + " min_score ASC")
                .param("seasonId", seasonId)
                .query((rs, rowNum) -> mapTier(rs))
                .list();
    }

    private List<SeasonPeriod> hydrateAll(List<PeriodHeader> headers) {
        if (headers.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = headers.stream().map(PeriodHeader::id).toList();
        Map<UUID, List<RankTier>> tiersBySeason =
                jdbc
                        .sql(
                                """
                                SELECT * FROM season_rank_tier
                                WHERE season_id IN (:ids)
                                ORDER BY season_id, min_score ASC
                                """)
                        .param("ids", ids)
                        .query((rs, rowNum) ->
                                Map.entry(rs.getObject("season_id", UUID.class), mapTier(rs)))
                        .list()
                        .stream()
                        .collect(
                                Collectors.groupingBy(
                                        Map.Entry::getKey,
                                        Collectors.mapping(
                                                Map.Entry::getValue, Collectors.toList())));
        return headers.stream()
                .map(h -> h.toDomain(tiersBySeason.getOrDefault(h.id(), List.of())))
                .toList();
    }

    private static RankTier mapTier(ResultSet rs) throws SQLException {
        return new RankTier(
                rs.getObject("id", UUID.class),
                rs.getInt("ordinal"),
                rs.getString("name"),
                rs.getLong("min_score"),
                rs.getLong("reward_gc"));
    }

    private static PeriodHeader mapHeader(ResultSet rs, int rowNum) throws SQLException {
        Timestamp closingAt = rs.getTimestamp("closing_started_at");
        Timestamp closedAt = rs.getTimestamp("closed_at");
        return new PeriodHeader(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("title"),
                rs.getTimestamp("start_at").toInstant(),
                rs.getTimestamp("end_at").toInstant(),
                rs.getString("timezone"),
                rs.getInt("review_window_hours"),
                rs.getInt("rule_version"),
                SeasonRewardPolicy.valueOf(rs.getString("reward_policy")),
                SeasonStatus.valueOf(rs.getString("status")),
                rs.getObject("close_idempotency_key", UUID.class),
                closingAt != null ? closingAt.toInstant() : null,
                closedAt != null ? closedAt.toInstant() : null,
                rs.getObject("created_by", UUID.class),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private record PeriodHeader(
            UUID id,
            String code,
            String title,
            Instant startAt,
            Instant endAt,
            String timezone,
            int reviewWindowHours,
            int ruleVersion,
            SeasonRewardPolicy rewardPolicy,
            SeasonStatus status,
            UUID closeIdempotencyKey,
            Instant closingStartedAt,
            Instant closedAt,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt,
            long version) {

        SeasonPeriod toDomain(List<RankTier> tiers) {
            return new SeasonPeriod(
                    id,
                    code,
                    title,
                    startAt,
                    endAt,
                    timezone,
                    reviewWindowHours,
                    ruleVersion,
                    rewardPolicy,
                    status,
                    closeIdempotencyKey,
                    closingStartedAt,
                    closedAt,
                    createdBy,
                    createdAt,
                    updatedAt,
                    version,
                    tiers);
        }
    }
}
