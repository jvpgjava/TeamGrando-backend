ALTER TABLE notification_item
    DROP CONSTRAINT IF EXISTS notification_item_type_check;

ALTER TABLE notification_item
    ADD CONSTRAINT notification_item_type_check CHECK (
        type IN (
            'ACCOUNT_ACTIVATED',
            'ASSET_READY',
            'ASSET_REJECTED',
            'SYSTEM_SECURITY',
            'ECONOMY_REVERSAL',
            'HABIT_REVIEWED',
            'HABIT_APPEAL_RESOLVED'
        )
    );

CREATE TABLE habit_template (
    id                     UUID PRIMARY KEY,
    code                   VARCHAR(64)  NOT NULL UNIQUE,
    title                  VARCHAR(140) NOT NULL,
    description            VARCHAR(500) NOT NULL,
    frequency              VARCHAR(16)  NOT NULL,
    proof_policy           VARCHAR(32)  NOT NULL,
    accessible_alternative VARCHAR(300),
    auto_approve           BOOLEAN      NOT NULL DEFAULT FALSE,
    active                 BOOLEAN      NOT NULL DEFAULT TRUE,
    created_by             UUID REFERENCES identity_account (id),
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    CONSTRAINT chk_habit_template_frequency CHECK (frequency IN ('DAILY', 'WEEKLY')),
    CONSTRAINT chk_habit_template_proof CHECK (
        proof_policy IN ('NONE', 'OPTIONAL', 'REQUIRED_WITH_ALTERNATIVE')
    )
);

CREATE TABLE habit_goal (
    id           UUID PRIMARY KEY,
    student_id   UUID         NOT NULL REFERENCES identity_account (id),
    template_id  UUID         NOT NULL REFERENCES habit_template (id),
    title        VARCHAR(140) NOT NULL,
    frequency    VARCHAR(16)  NOT NULL,
    timezone     VARCHAR(64)  NOT NULL,
    proof_policy VARCHAR(32)  NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    start_date   DATE         NOT NULL,
    end_date     DATE,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    version      BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_habit_goal_frequency CHECK (frequency IN ('DAILY', 'WEEKLY')),
    CONSTRAINT chk_habit_goal_proof CHECK (
        proof_policy IN ('NONE', 'OPTIONAL', 'REQUIRED_WITH_ALTERNATIVE')
    ),
    CONSTRAINT chk_habit_goal_status CHECK (status IN ('ACTIVE', 'PAUSED', 'ARCHIVED')),
    CONSTRAINT chk_habit_goal_dates CHECK (end_date IS NULL OR end_date >= start_date)
);

CREATE INDEX idx_habit_goal_student ON habit_goal (student_id, created_at DESC, id DESC);

CREATE TABLE habit_checkin (
    id                          UUID PRIMARY KEY,
    goal_id                     UUID         NOT NULL REFERENCES habit_goal (id),
    student_id                  UUID         NOT NULL REFERENCES identity_account (id),
    local_date                  DATE         NOT NULL,
    period_key                  VARCHAR(24)  NOT NULL,
    asset_id                    UUID REFERENCES media_asset (id),
    asset_sha256                VARCHAR(64),
    duplicate_hash_signal       BOOLEAN      NOT NULL DEFAULT FALSE,
    used_accessible_alternative BOOLEAN      NOT NULL DEFAULT FALSE,
    note                        VARCHAR(500),
    status                      VARCHAR(16)  NOT NULL,
    idempotency_key             UUID,
    submitted_at                TIMESTAMPTZ  NOT NULL,
    reviewed_at                 TIMESTAMPTZ,
    updated_at                  TIMESTAMPTZ  NOT NULL,
    version                     BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_habit_checkin_status CHECK (
        status IN ('SUBMITTED', 'APPROVED', 'REJECTED', 'REVOKED')
    ),
    CONSTRAINT uq_habit_checkin_goal_period UNIQUE (goal_id, period_key)
);

CREATE UNIQUE INDEX uq_habit_checkin_idem
    ON habit_checkin (student_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_habit_checkin_student_date
    ON habit_checkin (student_id, local_date DESC, id DESC);

CREATE INDEX idx_habit_checkin_review_queue
    ON habit_checkin (status, submitted_at ASC, id ASC);

CREATE INDEX idx_habit_checkin_hash
    ON habit_checkin (student_id, asset_sha256)
    WHERE asset_sha256 IS NOT NULL;

CREATE TABLE habit_review (
    id              UUID PRIMARY KEY,
    checkin_id      UUID         NOT NULL REFERENCES habit_checkin (id),
    reviewer_id     UUID         NOT NULL REFERENCES identity_account (id),
    decision        VARCHAR(16)  NOT NULL,
    reason          VARCHAR(500) NOT NULL,
    idempotency_key UUID         NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT chk_habit_review_decision CHECK (decision IN ('APPROVE', 'REJECT', 'REVOKE')),
    CONSTRAINT uq_habit_review_idem UNIQUE (checkin_id, idempotency_key)
);

CREATE INDEX idx_habit_review_checkin ON habit_review (checkin_id, created_at DESC);

CREATE TABLE habit_appeal (
    id                    UUID PRIMARY KEY,
    checkin_id            UUID         NOT NULL REFERENCES habit_checkin (id),
    review_id             UUID         NOT NULL REFERENCES habit_review (id),
    student_id            UUID         NOT NULL REFERENCES identity_account (id),
    reason                VARCHAR(500) NOT NULL,
    status                VARCHAR(16)  NOT NULL,
    resolution_reason     VARCHAR(500),
    resolved_by           UUID REFERENCES identity_account (id),
    open_idempotency_key  UUID         NOT NULL,
    resolve_idempotency_key UUID,
    created_at            TIMESTAMPTZ  NOT NULL,
    resolved_at           TIMESTAMPTZ,
    CONSTRAINT chk_habit_appeal_status CHECK (status IN ('OPEN', 'UPHELD', 'DENIED')),
    CONSTRAINT uq_habit_appeal_open_idem UNIQUE (checkin_id, open_idempotency_key)
);

CREATE UNIQUE INDEX uq_habit_appeal_single_open
    ON habit_appeal (checkin_id)
    WHERE status = 'OPEN';

CREATE INDEX idx_habit_appeal_checkin ON habit_appeal (checkin_id, created_at DESC);

-- Safe, inclusive default templates (never requiring body photos or penalizing rest)
INSERT INTO habit_template (
    id, code, title, description, frequency, proof_policy, accessible_alternative,
    auto_approve, active, created_at, updated_at
) VALUES
    ('22222222-2222-2222-2222-222222222201', 'STUDY_PREP', 'Preparar material de estudo',
     'Organizar resumo ou material técnico do dia sem exigir foto pessoal.',
     'DAILY', 'OPTIONAL', 'Relato textual curto do que foi organizado.', FALSE, TRUE,
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('22222222-2222-2222-2222-222222222202', 'HYDRATION_LOG', 'Registrar hidratação',
     'Registro voluntário de hidratação sem impor meta rígida de volume.',
     'DAILY', 'NONE', NULL, TRUE, TRUE,
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('22222222-2222-2222-2222-222222222203', 'MOBILITY_REST', 'Mobilidade ou descanso planejado',
     'Sessão leve de mobilidade ou descanso programado com alternativa acessível.',
     'WEEKLY', 'REQUIRED_WITH_ALTERNATIVE',
     'Confirmar descanso/mobilidade com breve observação textual caso não deseje anexar mídia.',
     FALSE, TRUE, '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z');
