package io.github.jvpgjava.teamgrando.game.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.game.application.port.out.GameBalanceRepository;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAssetType;
import io.github.jvpgjava.teamgrando.game.domain.model.GameBalance;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGameBalanceRepository implements GameBalanceRepository {

    private static final String BASE_SELECT =
            """
            SELECT student_id, asset_type, available, reserved, debt, updated_at, version
            FROM game_balance
            """;

    private final JdbcClient jdbc;

    public JdbcGameBalanceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<GameAssetType, GameBalance> findByStudentId(UUID studentId) {
        List<GameBalance> rows =
                jdbc.sql(BASE_SELECT + " WHERE student_id = :studentId")
                        .param("studentId", studentId)
                        .query(this::mapRow)
                        .list();
        Map<GameAssetType, GameBalance> map = new EnumMap<>(GameAssetType.class);
        for (GameBalance b : rows) {
            map.put(b.assetType(), b);
        }
        return map;
    }

    @Override
    public GameBalance findOrCreate(UUID studentId, GameAssetType assetType, Instant now) {
        OffsetDateTime ts = now.atOffset(ZoneOffset.UTC);
        jdbc.sql(
                        """
                        INSERT INTO game_balance (
                            student_id, asset_type, available, reserved, debt, updated_at, version
                        ) VALUES (:studentId, :assetType, 0, 0, 0, :ts, 0)
                        ON CONFLICT (student_id, asset_type) DO NOTHING
                        """)
                .param("studentId", studentId)
                .param("assetType", assetType.name())
                .param("ts", ts)
                .update();

        return jdbc.sql(BASE_SELECT + " WHERE student_id = :studentId AND asset_type = :assetType")
                .param("studentId", studentId)
                .param("assetType", assetType.name())
                .query(this::mapRow)
                .single();
    }

    @Override
    public GameBalance save(GameBalance balance) {
        jdbc.sql(
                        """
                        UPDATE game_balance
                        SET available = :available,
                            reserved = :reserved,
                            debt = :debt,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE student_id = :studentId AND asset_type = :assetType
                        """)
                .param("available", balance.available())
                .param("reserved", balance.reserved())
                .param("debt", balance.debt())
                .param("updatedAt", balance.updatedAt().atOffset(ZoneOffset.UTC))
                .param("studentId", balance.studentId())
                .param("assetType", balance.assetType().name())
                .update();
        balance.setVersion(balance.version() + 1);
        return balance;
    }

    private GameBalance mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new GameBalance(
                rs.getObject("student_id", UUID.class),
                GameAssetType.valueOf(rs.getString("asset_type")),
                rs.getLong("available"),
                rs.getLong("reserved"),
                rs.getLong("debt"),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }
}
