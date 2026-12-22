package io.github.jvpgjava.teamgrando.season.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonSnapshotRepository;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonRewardPolicy;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonSnapshot;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSeasonSnapshotRepository implements SeasonSnapshotRepository {

    private final JdbcClient jdbc;

    public JdbcSeasonSnapshotRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<SeasonSnapshot> findBySeasonAndStudent(UUID seasonId, UUID studentId) {
        return jdbc.sql(
                        """
                        SELECT * FROM season_snapshot
                        WHERE season_id = :seasonId AND student_id = :studentId
                        """)
                .param("seasonId", seasonId)
                .param("studentId", studentId)
                .query(JdbcSeasonSnapshotRepository::mapRow)
                .optional();
    }

    @Override
    public List<SeasonSnapshot> findBySeasonPage(
            UUID seasonId, Integer cursorRank, UUID cursorStudentId, int limitPlusOne) {
        StringBuilder sql =
                new StringBuilder("SELECT * FROM season_snapshot WHERE season_id = :seasonId");
        if (cursorRank != null && cursorStudentId != null) {
            sql.append(
                    " AND (dense_rank > :cursorRank OR (dense_rank = :cursorRank AND student_id >"
                            + " :cursorStudentId))");
        }
        sql.append(" ORDER BY dense_rank ASC, student_id ASC LIMIT :limit");

        JdbcClient.StatementSpec spec =
                jdbc.sql(sql.toString()).param("seasonId", seasonId).param("limit", limitPlusOne);
        if (cursorRank != null && cursorStudentId != null) {
            spec = spec.param("cursorRank", cursorRank).param("cursorStudentId", cursorStudentId);
        }
        return spec.query(JdbcSeasonSnapshotRepository::mapRow).list();
    }

    @Override
    public long countBySeason(UUID seasonId) {
        Long cnt =
                jdbc.sql("SELECT COUNT(*) FROM season_snapshot WHERE season_id = :seasonId")
                        .param("seasonId", seasonId)
                        .query(Long.class)
                        .single();
        return cnt != null ? cnt : 0L;
    }

    @Override
    public void insertAll(List<SeasonSnapshot> snapshots) {
        for (SeasonSnapshot s : snapshots) {
            jdbc.sql(
                            """
                            INSERT INTO season_snapshot (
                                id, season_id, student_id, display_handle, dense_rank, points,
                                tier_name, level_snapshot, reward_gc_awarded,
                                reward_policy_snapshot, rule_version_snapshot, created_at
                            ) VALUES (
                                :id, :seasonId, :studentId, :handle, :denseRank, :points,
                                :tierName, :levelSnapshot, :rewardGc,
                                :rewardPolicy, :ruleVersion, :createdAt
                            )
                            ON CONFLICT (season_id, student_id) DO NOTHING
                            """)
                    .param("id", s.id())
                    .param("seasonId", s.seasonId())
                    .param("studentId", s.studentId())
                    .param("handle", s.displayHandle())
                    .param("denseRank", s.denseRank())
                    .param("points", s.points())
                    .param("tierName", s.tierName())
                    .param("levelSnapshot", s.levelSnapshot())
                    .param("rewardGc", s.rewardGcAwarded())
                    .param("rewardPolicy", s.rewardPolicySnapshot().name())
                    .param("ruleVersion", s.ruleVersionSnapshot())
                    .param("createdAt", Timestamp.from(s.createdAt()))
                    .update();
        }
    }

    private static SeasonSnapshot mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new SeasonSnapshot(
                rs.getObject("id", UUID.class),
                rs.getObject("season_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getString("display_handle"),
                rs.getInt("dense_rank"),
                rs.getLong("points"),
                rs.getString("tier_name"),
                rs.getInt("level_snapshot"),
                rs.getLong("reward_gc_awarded"),
                SeasonRewardPolicy.valueOf(rs.getString("reward_policy_snapshot")),
                rs.getInt("rule_version_snapshot"),
                rs.getTimestamp("created_at").toInstant());
    }
}
