package io.github.jvpgjava.teamgrando.media.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.media.application.port.out.MediaAssetRepository;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetKind;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetStatus;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetVisibility;
import io.github.jvpgjava.teamgrando.media.domain.model.MediaAsset;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMediaAssetRepository implements MediaAssetRepository {

    private final JdbcClient jdbc;

    public JdbcMediaAssetRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<MediaAsset> findById(UUID id) {
        return jdbc.sql(
                        """
                        SELECT id, owner_id, kind, storage_key, mime_type, size_bytes, sha256,
                               status, visibility, rejection_reason, idempotency_key,
                               retention_until, created_at, updated_at, deleted_at
                        FROM media_asset
                        WHERE id = :id
                        """)
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public Optional<MediaAsset> findByOwnerAndIdempotencyKey(UUID ownerId, UUID idempotencyKey) {
        return jdbc.sql(
                        """
                        SELECT id, owner_id, kind, storage_key, mime_type, size_bytes, sha256,
                               status, visibility, rejection_reason, idempotency_key,
                               retention_until, created_at, updated_at, deleted_at
                        FROM media_asset
                        WHERE owner_id = :ownerId AND idempotency_key = :idempotencyKey
                        """)
                .param("ownerId", ownerId)
                .param("idempotencyKey", idempotencyKey)
                .query(this::mapRow)
                .optional();
    }

    @Override
    public long sumActiveBytesByOwner(UUID ownerId) {
        Long sum =
                jdbc.sql(
                                """
                                SELECT COALESCE(SUM(size_bytes), 0)
                                FROM media_asset
                                WHERE owner_id = :ownerId AND status IN ('QUARANTINED', 'READY')
                                """)
                        .param("ownerId", ownerId)
                        .query(Long.class)
                        .single();
        return sum != null ? sum : 0L;
    }

    @Override
    public MediaAsset save(MediaAsset asset) {
        int updated =
                jdbc.sql(
                                """
                                UPDATE media_asset
                                SET status = :status,
                                    rejection_reason = :rejectionReason,
                                    retention_until = :retentionUntil,
                                    updated_at = :updatedAt,
                                    deleted_at = :deletedAt
                                WHERE id = :id
                                """)
                        .param("status", asset.status().name())
                        .param("rejectionReason", asset.rejectionReason())
                        .param("retentionUntil", toOffset(asset.retentionUntil()))
                        .param("updatedAt", toOffset(asset.updatedAt()))
                        .param("deletedAt", toOffset(asset.deletedAt()))
                        .param("id", asset.id())
                        .update();

        if (updated == 0) {
            jdbc.sql(
                            """
                            INSERT INTO media_asset (
                                id, owner_id, kind, storage_key, mime_type, size_bytes, sha256,
                                status, visibility, rejection_reason, idempotency_key,
                                retention_until, created_at, updated_at, deleted_at
                            ) VALUES (
                                :id, :ownerId, :kind, :storageKey, :mimeType, :sizeBytes, :sha256,
                                :status, :visibility, :rejectionReason, :idempotencyKey,
                                :retentionUntil, :createdAt, :updatedAt, :deletedAt
                            )
                            """)
                    .param("id", asset.id())
                    .param("ownerId", asset.ownerId())
                    .param("kind", asset.kind().name())
                    .param("storageKey", asset.storageKey())
                    .param("mimeType", asset.mimeType())
                    .param("sizeBytes", asset.sizeBytes())
                    .param("sha256", asset.sha256())
                    .param("status", asset.status().name())
                    .param("visibility", asset.visibility().name())
                    .param("rejectionReason", asset.rejectionReason())
                    .param("idempotencyKey", asset.idempotencyKey())
                    .param("retentionUntil", toOffset(asset.retentionUntil()))
                    .param("createdAt", toOffset(asset.createdAt()))
                    .param("updatedAt", toOffset(asset.updatedAt()))
                    .param("deletedAt", toOffset(asset.deletedAt()))
                    .update();
        }
        return asset;
    }

    private MediaAsset mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime retentionUntil = rs.getObject("retention_until", OffsetDateTime.class);
        OffsetDateTime deletedAt = rs.getObject("deleted_at", OffsetDateTime.class);
        return new MediaAsset(
                rs.getObject("id", UUID.class),
                rs.getObject("owner_id", UUID.class),
                AssetKind.valueOf(rs.getString("kind")),
                rs.getString("storage_key"),
                rs.getString("mime_type"),
                rs.getLong("size_bytes"),
                rs.getString("sha256"),
                AssetStatus.valueOf(rs.getString("status")),
                AssetVisibility.valueOf(rs.getString("visibility")),
                rs.getString("rejection_reason"),
                rs.getObject("idempotency_key", UUID.class),
                retentionUntil != null ? retentionUntil.toInstant() : null,
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant(),
                deletedAt != null ? deletedAt.toInstant() : null);
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant != null ? instant.atOffset(ZoneOffset.UTC) : null;
    }
}
