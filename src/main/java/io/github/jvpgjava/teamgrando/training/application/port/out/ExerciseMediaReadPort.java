package io.github.jvpgjava.teamgrando.training.application.port.out;

import java.util.Optional;
import java.util.UUID;

public interface ExerciseMediaReadPort {

    Optional<MediaSnapshot> findById(UUID mediaAssetId);

    record MediaSnapshot(UUID id, String status, String kind, UUID ownerId) {
        public boolean isReady() {
            return "READY".equals(status);
        }
    }
}
