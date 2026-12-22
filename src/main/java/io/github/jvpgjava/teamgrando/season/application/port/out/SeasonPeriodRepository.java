package io.github.jvpgjava.teamgrando.season.application.port.out;

import io.github.jvpgjava.teamgrando.season.domain.model.SeasonPeriod;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeasonPeriodRepository {

    List<SeasonPeriod> findAll();

    Optional<SeasonPeriod> findById(UUID id);

    Optional<SeasonPeriod> findByIdForUpdate(UUID id);

    Optional<SeasonPeriod> findContainingOccurrence(Instant occurredAt);

    boolean existsByCode(String code);

    boolean existsOverlapping(Instant startAt, Instant endAt, UUID excludeSeasonId);

    SeasonPeriod insert(SeasonPeriod period);

    SeasonPeriod updateCheckingVersion(SeasonPeriod period, long expectedVersion);

    SeasonPeriod updateLocked(SeasonPeriod period);
}
