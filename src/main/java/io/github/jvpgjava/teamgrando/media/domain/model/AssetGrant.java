package io.github.jvpgjava.teamgrando.media.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public final class AssetGrant {

    private final UUID id;
    private final UUID assetId;
    private final UUID subjectId;
    private final AssetGrantScope scope;
    private final UUID grantedBy;
    private final Instant grantedAt;
    private Instant revokedAt;

    public AssetGrant(
            UUID id,
            UUID assetId,
            UUID subjectId,
            AssetGrantScope scope,
            UUID grantedBy,
            Instant grantedAt,
            Instant revokedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.assetId = Objects.requireNonNull(assetId, "assetId");
        this.subjectId = Objects.requireNonNull(subjectId, "subjectId");
        this.scope = Objects.requireNonNull(scope, "scope");
        this.grantedBy = Objects.requireNonNull(grantedBy, "grantedBy");
        this.grantedAt = Objects.requireNonNull(grantedAt, "grantedAt");
        this.revokedAt = revokedAt;
    }

    public boolean isActive() {
        return revokedAt == null;
    }

    public void revoke(Instant now) {
        if (this.revokedAt == null) {
            this.revokedAt = now;
        }
    }

    public UUID id() {
        return id;
    }

    public UUID assetId() {
        return assetId;
    }

    public UUID subjectId() {
        return subjectId;
    }

    public AssetGrantScope scope() {
        return scope;
    }

    public UUID grantedBy() {
        return grantedBy;
    }

    public Instant grantedAt() {
        return grantedAt;
    }

    public Instant revokedAt() {
        return revokedAt;
    }
}
