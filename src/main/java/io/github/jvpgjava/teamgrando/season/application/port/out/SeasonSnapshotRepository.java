package io.github.jvpgjava.teamgrando.season.application.port.out;

import io.github.jvpgjava.teamgrando.season.domain.model.SeasonSnapshot;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeasonSnapshotRepository {

    Optional<SeasonSnapshot> findBySeasonAndStudent(UUID seasonId, UUID studentId);

    List<SeasonSnapshot> findBySeasonPage(
            UUID seasonId, Integer cursorRank, UUID cursorStudentId, int limitPlusOne);

    long countBySeason(UUID seasonId);

    void insertAll(List<SeasonSnapshot> snapshots);
}
