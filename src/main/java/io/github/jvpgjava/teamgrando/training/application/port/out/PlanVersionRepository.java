package io.github.jvpgjava.teamgrando.training.application.port.out;

import io.github.jvpgjava.teamgrando.training.domain.model.PlanVersion;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public interface PlanVersionRepository {

    Optional<PlanVersion> findById(UUID id);

    Map<UUID, PlanVersion> findAllByIds(Collection<UUID> ids);

    Optional<PlanVersion> findDraftByPlanId(UUID planId);

    Optional<PlanVersion> findByPlanIdAndPublishIdempotencyKey(UUID planId, UUID idempotencyKey);

    int findMaxPublishedVersionNumber(UUID planId);

    List<PlanVersion> findPublishedSummariesByPlanIds(Collection<UUID> planIds);

    PlanVersion insert(PlanVersion version);

    PlanVersion updateDraftCheckingVersion(PlanVersion draft, long expectedVersion);
}
