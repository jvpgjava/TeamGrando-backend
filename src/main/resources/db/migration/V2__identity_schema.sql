-- F02: Identity accounts, roles, coach assignments, invitations, sessions, MFA, consents, privacy requests and minimal security audit.

CREATE TABLE identity_account (
    id UUID PRIMARY KEY,
    email_normalized VARCHAR(255) NOT NULL UNIQUE,
    display_name VARCHAR(120) NOT NULL,
    password_hash VARCHAR(255),
    status VARCHAR(32) NOT NULL CHECK (status IN ('PENDING_ACTIVATION', 'ACTIVE', 'SUSPENDED')),
    locale VARCHAR(16) NOT NULL DEFAULT 'pt-BR',
    timezone VARCHAR(64) NOT NULL DEFAULT 'America/Sao_Paulo',
    age_verified BOOLEAN NOT NULL DEFAULT FALSE,
    mfa_required BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE TABLE identity_role_assignment (
    account_id UUID NOT NULL REFERENCES identity_account (id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL CHECK (role IN ('OWNER', 'COACH', 'STUDENT', 'NUTRITIONIST', 'EDITOR', 'MODERATOR')),
    granted_by UUID REFERENCES identity_account (id),
    granted_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (account_id, role)
);

CREATE INDEX idx_identity_role_assignment_role ON identity_role_assignment (role);

CREATE TABLE identity_coach_assignment (
    id UUID PRIMARY KEY,
    coach_id UUID NOT NULL REFERENCES identity_account (id),
    student_id UUID NOT NULL REFERENCES identity_account (id),
    valid_from TIMESTAMPTZ NOT NULL,
    valid_to TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_by UUID NOT NULL REFERENCES identity_account (id),
    created_at TIMESTAMPTZ NOT NULL,
    CHECK (coach_id <> student_id),
    CHECK (valid_to IS NULL OR valid_to > valid_from)
);

CREATE UNIQUE INDEX uq_identity_coach_assignment_active
    ON identity_coach_assignment (coach_id, student_id)
    WHERE revoked_at IS NULL;

CREATE INDEX idx_identity_coach_assignment_coach ON identity_coach_assignment (coach_id, revoked_at);
CREATE INDEX idx_identity_coach_assignment_student ON identity_coach_assignment (student_id, revoked_at);

CREATE TABLE identity_invitation (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES identity_account (id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    invited_by UUID NOT NULL REFERENCES identity_account (id),
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_identity_invitation_account ON identity_invitation (account_id, created_at DESC);

CREATE TABLE identity_password_reset_token (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES identity_account (id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_identity_password_reset_account ON identity_password_reset_token (account_id, created_at DESC);

CREATE TABLE identity_session (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES identity_account (id),
    family_id UUID NOT NULL,
    refresh_token_hash VARCHAR(64) NOT NULL UNIQUE,
    transport VARCHAR(16) NOT NULL CHECK (transport IN ('WEB_COOKIE', 'MOBILE_BODY')),
    device_label VARCHAR(120) NOT NULL,
    user_agent_masked VARCHAR(160),
    ip_masked VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL,
    last_used_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    absolute_expires_at TIMESTAMPTZ NOT NULL,
    rotated_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    revocation_reason VARCHAR(64)
);

CREATE INDEX idx_identity_session_account ON identity_session (account_id, revoked_at);
CREATE INDEX idx_identity_session_family ON identity_session (family_id);

CREATE TABLE identity_mfa_factor (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL UNIQUE REFERENCES identity_account (id),
    secret_encrypted VARCHAR(255) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'ACTIVE')),
    enrolled_at TIMESTAMPTZ NOT NULL,
    verified_at TIMESTAMPTZ,
    last_used_step BIGINT
);

CREATE TABLE identity_mfa_recovery_code (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES identity_account (id),
    code_hash VARCHAR(64) NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    UNIQUE (account_id, code_hash)
);

CREATE TABLE identity_consent (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES identity_account (id),
    policy_version VARCHAR(32) NOT NULL,
    purpose VARCHAR(48) NOT NULL CHECK (
        purpose IN (
            'TERMS_OF_SERVICE',
            'PRIVACY_POLICY',
            'AGE_18_CONFIRMATION',
            'HEALTH_DATA_SHARING',
            'RANKING_OPT_IN',
            'SOCIAL_PROFILE_OPT_IN',
            'AI_ASSISTANT_OPT_IN'
        )
    ),
    choice VARCHAR(16) NOT NULL CHECK (choice IN ('GRANTED', 'REVOKED')),
    recorded_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_identity_consent_account_purpose ON identity_consent (account_id, purpose, recorded_at DESC);

CREATE TABLE identity_privacy_request (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES identity_account (id),
    request_type VARCHAR(16) NOT NULL CHECK (request_type IN ('EXPORT', 'ERASURE')),
    status VARCHAR(24) NOT NULL CHECK (status IN ('REQUESTED', 'IN_PROGRESS', 'COMPLETED', 'REJECTED')),
    reason VARCHAR(240),
    idempotency_key UUID NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    requested_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    UNIQUE (account_id, idempotency_key)
);

CREATE INDEX idx_identity_privacy_request_account ON identity_privacy_request (account_id, requested_at DESC);

CREATE TABLE identity_audit_event (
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

CREATE INDEX idx_identity_audit_event_occurred_at ON identity_audit_event (occurred_at DESC);
CREATE INDEX idx_identity_audit_event_actor ON identity_audit_event (actor_account_id, occurred_at DESC);
