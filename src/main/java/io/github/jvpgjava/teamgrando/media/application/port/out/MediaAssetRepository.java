package io.github.jvpgjava.teamgrando.media.application.port.out;

import io.github.jvpgjava.teamgrando.media.domain.model.MediaAsset;
import java.util.Optional;
import java.util.UUID;

public interface MediaAssetRepository {

    Optional<MediaAsset> findById(UUID id);

    Optional<MediaAsset> findByOwnerAndIdempotencyKey(UUID ownerId, UUID idempotencyKey);

    long sumActiveBytesByOwner(UUID ownerId);

    MediaAsset save(MediaAsset asset);
}
