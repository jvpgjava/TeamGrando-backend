package io.github.jvpgjava.teamgrando.media.domain.model;

import io.github.jvpgjava.teamgrando.common.error.ErrorCode;
import io.github.jvpgjava.teamgrando.media.domain.exception.MediaException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class MediaAsset {

    private final UUID id;
    private final UUID ownerId;
    private final AssetKind kind;
    private final String storageKey;
    private final String mimeType;
    private final long sizeBytes;
    private final String sha256;
    private AssetStatus status;
    private final AssetVisibility visibility;
    private String rejectionReason;
    private final UUID idempotencyKey;
    private Instant retentionUntil;
    private final Instant createdAt;
    private Instant updatedAt;
    private Instant deletedAt;

    public MediaAsset(
            UUID id,
            UUID ownerId,
            AssetKind kind,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String sha256,
            AssetStatus status,
            AssetVisibility visibility,
            String rejectionReason,
            UUID idempotencyKey,
            Instant retentionUntil,
            Instant createdAt,
            Instant updatedAt,
            Instant deletedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.ownerId = Objects.requireNonNull(ownerId, "ownerId");
        this.kind = Objects.requireNonNull(kind, "kind");
        this.storageKey = Objects.requireNonNull(storageKey, "storageKey");
        this.mimeType = Objects.requireNonNull(mimeType, "mimeType");
        if (sizeBytes <= 0) {
            throw new MediaException(ErrorCode.VALIDATION_ERROR, "Arquivo vazio não é permitido.");
        }
        this.sizeBytes = sizeBytes;
        this.sha256 = Objects.requireNonNull(sha256, "sha256");
        this.status = Objects.requireNonNull(status, "status");
        this.visibility = visibility != null ? visibility : AssetVisibility.PRIVATE;
        this.rejectionReason = rejectionReason;
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        this.retentionUntil = retentionUntil;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
        this.deletedAt = deletedAt;
    }

    public static MediaAsset createQuarantined(
            UUID id,
            UUID ownerId,
            AssetKind kind,
            String storageKey,
            String mimeType,
            long sizeBytes,
            String sha256,
            AssetVisibility visibility,
            UUID idempotencyKey,
            Instant now) {
        return new MediaAsset(
                id,
                ownerId,
                kind,
                storageKey,
                mimeType,
                sizeBytes,
                sha256,
                AssetStatus.QUARANTINED,
                visibility != null ? visibility : AssetVisibility.PRIVATE,
                null,
                idempotencyKey,
                null,
                now,
                now,
                null);
    }

    public void markReady(Instant now) {
        if (this.status != AssetStatus.QUARANTINED) {
            throw new MediaException(
                    ErrorCode.CONFLICT,
                    "Somente ativos em quarentena podem ser promovidos a READY.");
        }
        this.status = AssetStatus.READY;
        this.rejectionReason = null;
        this.updatedAt = now;
    }

    public void markRejected(String reason, Instant now) {
        if (this.status != AssetStatus.QUARANTINED) {
            throw new MediaException(
                    ErrorCode.CONFLICT, "Somente ativos em quarentena podem ser rejeitados.");
        }
        this.status = AssetStatus.REJECTED;
        this.rejectionReason = reason != null ? reason.trim() : "REJECTED_BY_SCANNER";
        this.updatedAt = now;
    }

    public void markDeleted(Instant retentionUntil, Instant now) {
        if (this.status == AssetStatus.DELETED) {
            return;
        }
        this.status = AssetStatus.DELETED;
        this.deletedAt = now;
        this.retentionUntil = Objects.requireNonNull(retentionUntil, "retentionUntil");
        this.updatedAt = now;
    }

    public boolean isDownloadable() {
        return status == AssetStatus.READY && deletedAt == null;
    }

    public UUID id() {
        return id;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public AssetKind kind() {
        return kind;
    }

    public String storageKey() {
        return storageKey;
    }

    public String mimeType() {
        return mimeType;
    }

    public long sizeBytes() {
        return sizeBytes;
    }

    public String sha256() {
        return sha256;
    }

    public AssetStatus status() {
        return status;
    }

    public AssetVisibility visibility() {
        return visibility;
    }

    public String rejectionReason() {
        return rejectionReason;
    }

    public UUID idempotencyKey() {
        return idempotencyKey;
    }

    public Instant retentionUntil() {
        return retentionUntil;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant deletedAt() {
        return deletedAt;
    }
}
