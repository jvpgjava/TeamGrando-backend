package io.github.jvpgjava.teamgrando.media.application.port.out;

import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrant;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrantScope;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface AssetGrantRepository {

    boolean hasActiveGrant(UUID assetId, UUID subjectId, AssetGrantScope scope);

    Optional<AssetGrant> findActiveGrant(UUID assetId, UUID subjectId, AssetGrantScope scope);

    AssetGrant save(AssetGrant grant);

    void revoke(UUID assetId, UUID subjectId, AssetGrantScope scope, Instant now);
}
