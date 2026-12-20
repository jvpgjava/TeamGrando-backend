package io.github.jvpgjava.teamgrando.media.application.port.in;

import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrantScope;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetStatus;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import java.io.InputStream;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

public interface MediaAssetUseCase {

    UploadResult upload(UploadCommand command);

    AssetMetadataResult getMetadata(
            UUID actorId, Set<String> actorRoles, boolean mfaEnrollmentRequired, UUID assetId);

    AssetDownloadResult openDownload(DownloadCommand command);

    void deleteAsset(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID assetId,
            String traceId);

    void grantReadAccess(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID assetId,
            UUID subjectId,
            String traceId);

    void revokeReadAccess(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID assetId,
            UUID subjectId,
            String traceId);

    record UploadCommand(
            UUID actorId,
            UUID idempotencyKey,
            AssetKind kind,
            AssetVisibility visibility,
            String originalFilename,
            String declaredMimeType,
            byte[] content,
            String traceId) {}

    record DownloadCommand(
            UUID actorId,
            Set<String> actorRoles,
            boolean mfaEnrollmentRequired,
            UUID assetId,
            Long rangeStart,
            Long rangeEnd) {}

    record AssetMetadataResult(
            UUID assetId,
            UUID ownerId,
            AssetKind kind,
            AssetStatus status,
            AssetVisibility visibility,
            String mimeType,
            long sizeBytes,
            String sha256,
            String rejectionReason,
            Instant createdAt,
            Instant retentionUntil) {}

    record UploadResult(AssetMetadataResult asset, boolean replayed) {}

    record AssetDownloadResult(
            UUID assetId,
            String mimeType,
            long totalSizeBytes,
            long rangeStart,
            long rangeEnd,
            boolean partialContent,
            InputStream stream) {
        public long contentLength() {
            return (rangeEnd - rangeStart) + 1;
        }
    }

    record GrantSummary(UUID assetId, UUID subjectId, AssetGrantScope scope) {}
}
