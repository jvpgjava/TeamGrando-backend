package io.github.jvpgjava.teamgrando.media.adapter.out.persistence;

import io.github.jvpgjava.teamgrando.media.application.port.out.AssetGrantRepository;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrant;
import io.github.jvpgjava.teamgrando.media.domain.model.AssetGrantScope;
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
public class JdbcAssetGrantRepository implements AssetGrantRepository {

    private final JdbcClient jdbc;

    public JdbcAssetGrantRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean hasActiveGrant(UUID assetId, UUID subjectId, AssetGrantScope scope) {
        return findActiveGrant(assetId, subjectId, scope).isPresent();
    }

    @Override
    public Optional<AssetGrant> findActiveGrant(
            UUID assetId, UUID subjectId, AssetGrantScope scope) {
        return jdbc.sql(
                        """
                        SELECT id, asset_id, subject_id, scope, granted_by, granted_at, revoked_at
                        FROM media_asset_grant
                        WHERE asset_id = :assetId
                          AND subject_id = :subjectId
                          AND scope = :scope
                          AND revoked_at IS NULL
                        """)
                .param("assetId", assetId)
                .param("subjectId", subjectId)
                .param("scope", scope.name())
                .query(this::mapRow)
                .optional();
    }

    @Override
    public AssetGrant save(AssetGrant grant) {
        jdbc.sql(
                        """
                        INSERT INTO media_asset_grant (
                            id, asset_id, subject_id, scope, granted_by, granted_at, revoked_at
                        ) VALUES (
                            :id, :assetId, :subjectId, :scope, :grantedBy, :grantedAt, :revokedAt
                        )
                        """)
                .param("id", grant.id())
                .param("assetId", grant.assetId())
                .param("subjectId", grant.subjectId())
                .param("scope", grant.scope().name())
                .param("grantedBy", grant.grantedBy())
                .param("grantedAt", grant.grantedAt().atOffset(ZoneOffset.UTC))
                .param(
                        "revokedAt",
                        grant.revokedAt() != null
                                ? grant.revokedAt().atOffset(ZoneOffset.UTC)
                                : null)
                .update();
        return grant;
    }

    @Override
    public void revoke(UUID assetId, UUID subjectId, AssetGrantScope scope, Instant now) {
        jdbc.sql(
                        """
                        UPDATE media_asset_grant
                        SET revoked_at = :now
                        WHERE asset_id = :assetId
                          AND subject_id = :subjectId
                          AND scope = :scope
                          AND revoked_at IS NULL
                        """)
                .param("now", now.atOffset(ZoneOffset.UTC))
                .param("assetId", assetId)
                .param("subjectId", subjectId)
                .param("scope", scope.name())
                .update();
    }

    private AssetGrant mapRow(ResultSet rs, int rowNum) throws SQLException {
        OffsetDateTime revokedAt = rs.getObject("revoked_at", OffsetDateTime.class);
        return new AssetGrant(
                rs.getObject("id", UUID.class),
                rs.getObject("asset_id", UUID.class),
                rs.getObject("subject_id", UUID.class),
                AssetGrantScope.valueOf(rs.getString("scope")),
                rs.getObject("granted_by", UUID.class),
                rs.getObject("granted_at", OffsetDateTime.class).toInstant(),
                revokedAt != null ? revokedAt.toInstant() : null);
    }
}
