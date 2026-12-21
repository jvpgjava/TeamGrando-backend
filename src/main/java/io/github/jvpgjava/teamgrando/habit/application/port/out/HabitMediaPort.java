package io.github.jvpgjava.teamgrando.habit.application.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface HabitMediaPort {

    Optional<MediaInfo> findById(UUID assetId);

    void grantReviewerReadAccess(UUID assetId, UUID reviewerId, UUID grantedBy, Instant now);

    record MediaInfo(UUID id, UUID ownerId, String status, String sha256) {
        public boolean isReady() {
            return "READY".equals(status);
        }
    }
}
