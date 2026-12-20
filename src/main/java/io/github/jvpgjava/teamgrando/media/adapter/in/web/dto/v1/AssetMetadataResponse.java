package io.github.jvpgjava.teamgrando.media.adapter.in.web.dto.v1;

import java.time.Instant;
import java.util.UUID;

public record AssetMetadataResponse(
        UUID assetId,
        UUID ownerId,
        String kind,
        String status,
        String visibility,
        String mimeType,
        long sizeBytes,
        String sha256,
        String rejectionReason,
        Instant createdAt,
        Instant retentionUntil) {}
