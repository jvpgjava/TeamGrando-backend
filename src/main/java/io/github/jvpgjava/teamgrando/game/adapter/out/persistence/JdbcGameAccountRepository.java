package io.github.jvpgjava.teamgrando.game.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.game.application.port.out.GameAccountRepository;
import io.github.jvpgjava.teamgrando.game.domain.model.GameAccount;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcGameAccountRepository implements GameAccountRepository {

    private static final String BASE_SELECT =
            """
            SELECT student_id, current_level, highest_level_achieved, created_at, updated_at, version
            FROM game_account
            """;

    private final JdbcClient jdbc;

    public JdbcGameAccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<GameAccount> findByStudentId(UUID studentId) {
        return jdbc.sql(BASE_SELECT + " WHERE student_id = :studentId")
                .param("studentId", studentId)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public GameAccount ensureAndLock(UUID studentId, Instant now) {
        OffsetDateTime ts = now.atOffset(ZoneOffset.UTC);
        jdbc.sql(
                        """
                        INSERT INTO game_account (
                            student_id, current_level, highest_level_achieved,
                            created_at, updated_at, version
                        ) VALUES (:studentId, 1, 1, :ts, :ts, 0)
                        ON CONFLICT (student_id) DO NOTHING
                        """)
                .param("studentId", studentId)
                .param("ts", ts)
                .update();

        return jdbc.sql(BASE_SELECT + " WHERE student_id = :studentId FOR UPDATE")
                .param("studentId", studentId)
                .query(this::mapRow)
                .single();
    }

    @Override
    public GameAccount update(GameAccount account) {
        jdbc.sql(
                        """
                        UPDATE game_account
                        SET current_level = :currentLevel,
                            highest_level_achieved = :highestLevel,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE student_id = :studentId
                        """)
                .param("currentLevel", account.currentLevel())
                .param("highestLevel", account.highestLevelAchieved())
                .param("updatedAt", account.updatedAt().atOffset(ZoneOffset.UTC))
                .param("studentId", account.studentId())
                .update();
        account.setVersion(account.version() + 1);
        return account;
    }

    private GameAccount mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new GameAccount(
                rs.getObject("student_id", UUID.class),
                rs.getInt("current_level"),
                rs.getInt("highest_level_achieved"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                rs.getLong("version"));
    }
}
