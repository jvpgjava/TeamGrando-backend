package io.github.jvpgjava.teamgrando.season.application.port.out;

import io.github.jvpgjava.teamgrando.season.domain.model.SeasonParticipation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeasonParticipationRepository {

    Optional<SeasonParticipation> findBySeasonAndStudent(UUID seasonId, UUID studentId);

    List<SeasonParticipation> findOptedInBySeason(UUID seasonId);

    SeasonParticipation upsert(SeasonParticipation participation);
}
