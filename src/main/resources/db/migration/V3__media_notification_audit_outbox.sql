-- F03: Private media assets + ACL grants, notifications + preferences, append-only audit and transactional outbox/inbox.

CREATE TABLE media_asset (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL REFERENCES identity_account (id),
    kind VARCHAR(32) NOT NULL CHECK (kind IN ('IMAGE_AVATAR', 'IMAGE_EVIDENCE', 'DOCUMENT_PDF', 'VIDEO_CLIP')),
    storage_key VARCHAR(160) NOT NULL UNIQUE,
    mime_type VARCHAR(120) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0),
    sha256 VARCHAR(64) NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('QUARANTINED', 'READY', 'REJECTED', 'DELETED')),
    visibility VARCHAR(32) NOT NULL CHECK (visibility IN ('PRIVATE', 'RESTRICTED_INTERNAL')),
    rejection_reason VARCHAR(160),
    idempotency_key UUID NOT NULL,
    retention_until TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ,
    UNIQUE (owner_id, idempotency_key)
);

CREATE INDEX idx_media_asset_owner_status ON media_asset (owner_id, status, created_at DESC);

CREATE TABLE media_asset_grant (
    id UUID PRIMARY KEY,
    asset_id UUID NOT NULL REFERENCES media_asset (id) ON DELETE CASCADE,
    subject_id UUID NOT NULL REFERENCES identity_account (id),
    scope VARCHAR(24) NOT NULL CHECK (scope IN ('READ')),
    granted_by UUID NOT NULL REFERENCES identity_account (id),
    granted_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_media_asset_grant_active
    ON media_asset_grant (asset_id, subject_id, scope)
    WHERE revoked_at IS NULL;

CREATE INDEX idx_media_asset_grant_subject ON media_asset_grant (subject_id, revoked_at);

CREATE TABLE notification_item (
    id UUID PRIMARY KEY,
    recipient_id UUID NOT NULL REFERENCES identity_account (id),
    type VARCHAR(48) NOT NULL CHECK (type IN ('ACCOUNT_ACTIVATED', 'ASSET_READY', 'ASSET_REJECTED', 'SYSTEM_SECURITY')),
    linked_id UUID,
    title VARCHAR(140) NOT NULL,
    message VARCHAR(320) NOT NULL,
    source_event_id UUID,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX uq_notification_item_recipient_event
    ON notification_item (recipient_id, source_event_id)
    WHERE source_event_id IS NOT NULL;

CREATE INDEX idx_notification_item_recipient ON notification_item (recipient_id, created_at DESC, id DESC);

CREATE TABLE notification_preference (
    account_id UUID PRIMARY KEY REFERENCES identity_account (id),
    in_app_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE audit_entry (
    id UUID PRIMARY KEY,
    actor_account_id UUID,
    action VARCHAR(64) NOT NULL,
    target_type VARCHAR(48) NOT NULL,
    target_id VARCHAR(64),
    outcome VARCHAR(16) NOT NULL CHECK (outcome IN ('SUCCESS', 'FAILURE', 'DENIED')),
    reason VARCHAR(160),
    trace_id VARCHAR(64),
    occurred_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_audit_entry_occurred_at ON audit_entry (occurred_at DESC, id DESC);
CREATE INDEX idx_audit_entry_actor ON audit_entry (actor_account_id, occurred_at DESC, id DESC);
CREATE INDEX idx_audit_entry_action ON audit_entry (action, occurred_at DESC);

CREATE TABLE infra_outbox (
    event_id UUID PRIMARY KEY,
    event_type VARCHAR(80) NOT NULL,
    schema_version INT NOT NULL CHECK (schema_version >= 1),
    aggregate_id UUID NOT NULL,
    trace_id VARCHAR(64),
    payload_json TEXT NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'PROCESSED', 'DEAD_LETTER')),
    attempts INT NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    max_attempts INT NOT NULL DEFAULT 5 CHECK (max_attempts >= 1),
    available_at TIMESTAMPTZ NOT NULL,
    lease_owner VARCHAR(80),
    lease_expires_at TIMESTAMPTZ,
    last_error VARCHAR(240),
    created_at TIMESTAMPTZ NOT NULL,
    processed_at TIMESTAMPTZ
);

CREATE INDEX idx_infra_outbox_status_available ON infra_outbox (status, available_at);

CREATE TABLE infra_inbox (
    consumer_name VARCHAR(80) NOT NULL,
    event_id UUID NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (consumer_name, event_id)
);
