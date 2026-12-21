package io.github.jvpgjava.teamgrando.nutrition.application.port.out;

import java.util.Optional;
import java.util.UUID;

public interface NutritionMediaPort {

    Optional<MediaInfo> findById(UUID assetId);

    record MediaInfo(UUID id, UUID ownerId, String status, String mimeType) {
        public boolean isReadyImage() {
            return "READY".equals(status) && mimeType != null && mimeType.startsWith("image/");
        }
    }
}
