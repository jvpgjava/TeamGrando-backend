package io.github.jvpgjava.teamgrando.season.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.season.application.port.out.SeasonParticipationRepository;
import io.github.jvpgjava.teamgrando.season.domain.model.SeasonParticipation;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSeasonParticipationRepository implements SeasonParticipationRepository {

    private final JdbcClient jdbc;

    public JdbcSeasonParticipationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<SeasonParticipation> findBySeasonAndStudent(UUID seasonId, UUID studentId) {
        return jdbc.sql(
                        """
                        SELECT * FROM season_participation
                        WHERE season_id = :seasonId AND student_id = :studentId
                        """)
                .param("seasonId", seasonId)
                .param("studentId", studentId)
                .query(JdbcSeasonParticipationRepository::mapRow)
                .optional();
    }

    @Override
    public List<SeasonParticipation> findOptedInBySeason(UUID seasonId) {
        return jdbc.sql(
                        """
                        SELECT * FROM season_participation
                        WHERE season_id = :seasonId AND opted_in = TRUE
                        """)
                .param("seasonId", seasonId)
                .query(JdbcSeasonParticipationRepository::mapRow)
                .list();
    }

    @Override
    public SeasonParticipation upsert(SeasonParticipation p) {
        jdbc.sql(
                        """
                        INSERT INTO season_participation (
                            season_id, student_id, display_handle, opted_in,
                            opted_in_at, opted_out_at, updated_at
                        ) VALUES (
                            :seasonId, :studentId, :handle, :optedIn,
                            :optedInAt, :optedOutAt, :updatedAt
                        )
                        ON CONFLICT (season_id, student_id)
                        DO UPDATE SET
                            display_handle = EXCLUDED.display_handle,
                            opted_in = EXCLUDED.opted_in,
                            opted_out_at = EXCLUDED.opted_out_at,
                            updated_at = EXCLUDED.updated_at
                        """)
                .param("seasonId", p.seasonId())
                .param("studentId", p.studentId())
                .param("handle", p.displayHandle())
                .param("optedIn", p.optedIn())
                .param("optedInAt", Timestamp.from(p.optedInAt()))
                .param("optedOutAt", p.optedOutAt() != null ? Timestamp.from(p.optedOutAt()) : null)
                .param("updatedAt", Timestamp.from(p.updatedAt()))
                .update();
        return p;
    }

    private static SeasonParticipation mapRow(ResultSet rs, int rowNum) throws SQLException {
        Timestamp optedOutAt = rs.getTimestamp("opted_out_at");
        return new SeasonParticipation(
                rs.getObject("season_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getString("display_handle"),
                rs.getBoolean("opted_in"),
                rs.getTimestamp("opted_in_at").toInstant(),
                optedOutAt != null ? optedOutAt.toInstant() : null,
                rs.getTimestamp("updated_at").toInstant());
    }
}
