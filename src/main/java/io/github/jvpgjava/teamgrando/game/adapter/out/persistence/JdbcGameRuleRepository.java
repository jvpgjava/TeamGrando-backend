package io.github.jvpgjava.teamgrando.game.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.game.application.port.out.GameRuleRepository;
import io.github.jvpgjava.teamgrando.game.domain.model.GameEventType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameRule;
import io.github.jvpgjava.teamgrando.game.domain.model.GameRuleStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGameRuleRepository implements GameRuleRepository {

    private static final String BASE_SELECT =
            """
            SELECT id, event_type, version_number, status, xp_delta, ps_delta, gc_delta,
                   daily_cap, active_from, description, activate_idempotency_key,
                   created_by, created_at, activated_at
            FROM game_rule
            """;

    private final JdbcClient jdbc;

    public JdbcGameRuleRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<GameRule> findAll() {
        return jdbc.sql(BASE_SELECT + " ORDER BY event_type ASC, version_number DESC")
                .query(this::mapRow)
                .list();
    }

    @Override
    public Optional<GameRule> findById(UUID id) {
        return jdbc.sql(BASE_SELECT + " WHERE id = :id")
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<GameRule> findActiveByEventType(GameEventType eventType) {
        return jdbc.sql(BASE_SELECT + " WHERE event_type = :eventType AND status = 'ACTIVE'")
                .param("eventType", eventType.name())
                .query(this::mapRow)
                .optional();
    }

    @Override
    public int findMaxVersionNumber(GameEventType eventType) {
        Integer max =
                jdbc.sql(
                                "SELECT COALESCE(MAX(version_number), 0) FROM game_rule WHERE"
                                        + " event_type = :eventType")
                        .param("eventType", eventType.name())
                        .query(Integer.class)
                        .single();
        return max != null ? max : 0;
    }

    @Override
    public GameRule insert(GameRule rule) {
        jdbc.sql(
                        """
                        INSERT INTO game_rule (
                            id, event_type, version_number, status, xp_delta, ps_delta, gc_delta,
                            daily_cap, active_from, description, activate_idempotency_key,
                            created_by, created_at, activated_at
                        ) VALUES (
                            :id, :eventType, :versionNumber, :status, :xpDelta, :psDelta, :gcDelta,
                            :dailyCap, :activeFrom, :description, :activateIdempotencyKey,
                            :createdBy, :createdAt, :activatedAt
                        )
                        """)
                .param("id", rule.id())
                .param("eventType", rule.eventType().name())
                .param("versionNumber", rule.versionNumber())
                .param("status", rule.status().name())
                .param("xpDelta", rule.xpDelta())
                .param("psDelta", rule.psDelta())
                .param("gcDelta", rule.gcDelta())
                .param("dailyCap", rule.dailyCap())
                .param("activeFrom", toOffset(rule.activeFrom()))
                .param("description", rule.description())
                .param("activateIdempotencyKey", rule.activateIdempotencyKey())
                .param("createdBy", rule.createdBy())
                .param("createdAt", toOffset(rule.createdAt()))
                .param("activatedAt", toOffset(rule.activatedAt()))
                .update();
        return rule;
    }

    @Override
    public GameRule update(GameRule rule) {
        jdbc.sql(
                        """
                        UPDATE game_rule
                        SET status = :status,
                            active_from = :activeFrom,
                            activate_idempotency_key = :activateIdempotencyKey,
                            activated_at = :activatedAt
                        WHERE id = :id
                        """)
                .param("status", rule.status().name())
                .param("activeFrom", toOffset(rule.activeFrom()))
                .param("activateIdempotencyKey", rule.activateIdempotencyKey())
                .param("activatedAt", toOffset(rule.activatedAt()))
                .param("id", rule.id())
                .update();
        return rule;
    }

    private GameRule mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime activeFrom = rs.getObject("active_from", OffsetDateTime.class);
        OffsetDateTime activatedAt = rs.getObject("activated_at", OffsetDateTime.class);
        return new GameRule(
                rs.getObject("id", UUID.class),
                GameEventType.valueOf(rs.getString("event_type")),
                rs.getInt("version_number"),
                GameRuleStatus.valueOf(rs.getString("status")),
                rs.getInt("xp_delta"),
                rs.getInt("ps_delta"),
                rs.getInt("gc_delta"),
                rs.getObject("daily_cap", Integer.class),
                activeFrom != null ? activeFrom.toInstant() : null,
                rs.getString("description"),
                rs.getObject("activate_idempotency_key", UUID.class),
                rs.getObject("created_by", UUID.class),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                activatedAt != null ? activatedAt.toInstant() : null);
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
