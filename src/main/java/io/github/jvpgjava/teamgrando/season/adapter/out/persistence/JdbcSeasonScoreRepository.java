package io.github.jvpgjava.teamgrando.season.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonScoreRepository;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonScore;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSeasonScoreRepository implements SeasonScoreRepository {

    private final JdbcClient jdbc;

    public JdbcSeasonScoreRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<SeasonScore> findBySeasonAndStudent(UUID seasonId, UUID studentId) {
        return jdbc.sql(
                        """
                        SELECT * FROM season_score
                        WHERE season_id = :seasonId AND student_id = :studentId
                        """)
                .param("seasonId", seasonId)
                .param("studentId", studentId)
                .query(JdbcSeasonScoreRepository::mapScore)
                .optional();
    }

    @Override
    public SeasonScore ensureAndLock(UUID seasonId, UUID studentId, Instant now) {
        jdbc.sql(
                        """
                        INSERT INTO season_score (season_id, student_id, points, updated_at, version)
                        VALUES (:seasonId, :studentId, 0, :now, 0)
                        ON CONFLICT (season_id, student_id) DO NOTHING
                        """)
                .param("seasonId", seasonId)
                .param("studentId", studentId)
                .param("now", Timestamp.from(now))
                .update();
        return jdbc.sql(
                        """
                        SELECT * FROM season_score
                        WHERE season_id = :seasonId AND student_id = :studentId
                        FOR UPDATE
                        """)
                .param("seasonId", seasonId)
                .param("studentId", studentId)
                .query(JdbcSeasonScoreRepository::mapScore)
                .single();
    }

    @Override
    public SeasonScore update(SeasonScore score) {
        jdbc.sql(
                        """
                        UPDATE season_score
                        SET points = :points,
                            updated_at = :updatedAt,
                            version = version + 1
                        WHERE season_id = :seasonId AND student_id = :studentId
                        """)
                .param("seasonId", score.seasonId())
                .param("studentId", score.studentId())
                .param("points", score.points())
                .param("updatedAt", Timestamp.from(score.updatedAt()))
                .update();
        score.setVersion(score.version() + 1);
        return score;
    }

    @Override
    public boolean recordScoreEventIfAbsent(
            UUID seasonId,
            UUID studentId,
            UUID ledgerEntryId,
            long delta,
            Instant occurredAt,
            boolean postCloseAdjustment,
            Instant now) {
        int inserted =
                jdbc.sql(
                                """
                                INSERT INTO season_score_event (
                                    id, season_id, student_id, ledger_entry_id, delta,
                                    occurred_at, post_close_adjustment, created_at
                                ) VALUES (
                                    :id, :seasonId, :studentId, :entryId, :delta,
                                    :occurredAt, :postClose, :now
                                )
                                ON CONFLICT (season_id, ledger_entry_id) DO NOTHING
                                """)
                        .param("id", UUID.randomUUID())
                        .param("seasonId", seasonId)
                        .param("studentId", studentId)
                        .param("entryId", ledgerEntryId)
                        .param("delta", delta)
                        .param("occurredAt", Timestamp.from(occurredAt))
                        .param("postClose", postCloseAdjustment)
                        .param("now", Timestamp.from(now))
                        .update();
        return inserted > 0;
    }

    @Override
    public List<RankedParticipantRow> findAllOptedInOrdered(UUID seasonId) {
        return jdbc.sql(
                        """
                        SELECT p.student_id, p.display_handle, COALESCE(s.points, 0) AS points
                        FROM season_participation p
                        LEFT JOIN season_score s
                               ON s.season_id = p.season_id AND s.student_id = p.student_id
                        WHERE p.season_id = :seasonId AND p.opted_in = TRUE
                        ORDER BY COALESCE(s.points, 0) DESC, p.student_id ASC
                        """)
                .param("seasonId", seasonId)
                .query(JdbcSeasonScoreRepository::mapRanked)
                .list();
    }

    @Override
    public List<RankedParticipantRow> findOptedInRankingPage(
            UUID seasonId, Long cursorPoints, UUID cursorStudentId, int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder(
                        """
                        SELECT p.student_id, p.display_handle, COALESCE(s.points, 0) AS points
                        FROM season_participation p
                        LEFT JOIN season_score s
                               ON s.season_id = p.season_id AND s.student_id = p.student_id
                        WHERE p.season_id = :seasonId AND p.opted_in = TRUE
                        """);
        if (cursorPoints != null && cursorStudentId != null) {
            sql.append(
                    " AND (COALESCE(s.points, 0) < :cursorPoints OR (COALESCE(s.points, 0) ="
                            + " :cursorPoints AND p.student_id > :cursorStudentId))");
        }
        sql.append(" ORDER BY COALESCE(s.points, 0) DESC, p.student_id ASC LIMIT :limit");

        JdbcClient.StatementSpec spec =
                jdbc.sql(sql.toString()).param("seasonId", seasonId).param("limit", limitPlusOne);
        if (cursorPoints != null && cursorStudentId != null) {
            spec =
                    spec.param("cursorPoints", cursorPoints)
                            .param("cursorStudentId", cursorStudentId);
        }
        return spec.query(JdbcSeasonScoreRepository::mapRanked).list();
    }

    @Override
    public int countDistinctHigherScores(UUID seasonId, long points) {
        Integer count =
                jdbc.sql(
                                """
                                SELECT COUNT(DISTINCT COALESCE(s.points, 0))
                                FROM season_participation p
                                LEFT JOIN season_score s
                                       ON s.season_id = p.season_id AND s.student_id = p.student_id
                                WHERE p.season_id = :seasonId
                                  AND p.opted_in = TRUE
                                  AND COALESCE(s.points, 0) > :points
                                """)
                        .param("seasonId", seasonId)
                        .param("points", points)
                        .query(Integer.class)
                        .single();
        return count != null ? count : 0;
    }

    private static SeasonScore mapScore(ResultSet rs, int rowNum) throws SQLException {
        return new SeasonScore(
                rs.getObject("season_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getLong("points"),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private static RankedParticipantRow mapRanked(ResultSet rs, int rowNum) throws SQLException {
        return new RankedParticipantRow(
                rs.getObject("student_id", UUID.class),
                rs.getString("display_handle"),
                rs.getLong("points"));
    }
}
