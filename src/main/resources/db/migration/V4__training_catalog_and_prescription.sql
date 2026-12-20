CREATE TABLE training_exercise (
    id                    UUID PRIMARY KEY,
    name                  VARCHAR(140) NOT NULL,
    muscle_group          VARCHAR(80)  NOT NULL,
    modality              VARCHAR(32)  NOT NULL,
    unit                  VARCHAR(16)  NOT NULL,
    instructions          VARCHAR(2000) NOT NULL,
    accessibility_caption VARCHAR(500),
    media_source          VARCHAR(200),
    media_license         VARCHAR(120),
    media_asset_id        UUID REFERENCES media_asset (id),
    media_required        BOOLEAN      NOT NULL DEFAULT FALSE,
    archived              BOOLEAN      NOT NULL DEFAULT FALSE,
    archived_at           TIMESTAMPTZ,
    created_by            UUID         NOT NULL REFERENCES identity_account (id),
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_training_exercise_modality CHECK (
        modality IN ('EXTERNAL_WEIGHT', 'BODYWEIGHT', 'TIME', 'ASSISTED')
    ),
    CONSTRAINT chk_training_exercise_unit CHECK (
        unit IN ('KG', 'SECONDS', 'REPS')
    )
);

CREATE INDEX idx_training_exercise_catalog
    ON training_exercise (archived, muscle_group, created_at DESC, id DESC);

CREATE INDEX idx_training_exercise_created
    ON training_exercise (created_at DESC, id DESC);

CREATE TABLE training_plan (
    id          UUID PRIMARY KEY,
    coach_id    UUID         NOT NULL REFERENCES identity_account (id),
    title       VARCHAR(140) NOT NULL,
    description VARCHAR(1000),
    archived    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL,
    updated_at  TIMESTAMPTZ  NOT NULL,
    version     BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX idx_training_plan_coach
    ON training_plan (coach_id, created_at DESC, id DESC);

CREATE TABLE training_plan_version (
    id                      UUID PRIMARY KEY,
    plan_id                 UUID         NOT NULL REFERENCES training_plan (id),
    version_number          INTEGER      NOT NULL,
    status                  VARCHAR(16)  NOT NULL,
    title_snapshot          VARCHAR(140) NOT NULL,
    description_snapshot    VARCHAR(1000),
    publish_idempotency_key UUID,
    published_at            TIMESTAMPTZ,
    created_by              UUID         NOT NULL REFERENCES identity_account (id),
    created_at              TIMESTAMPTZ  NOT NULL,
    updated_at              TIMESTAMPTZ  NOT NULL,
    version                 BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_training_plan_version_status CHECK (
        status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')
    ),
    CONSTRAINT chk_training_plan_version_number CHECK (
        (status = 'DRAFT' AND version_number = 0)
        OR (status IN ('PUBLISHED', 'ARCHIVED') AND version_number >= 1)
    ),
    CONSTRAINT uq_training_plan_version_number UNIQUE (plan_id, version_number)
);

CREATE UNIQUE INDEX uq_training_plan_single_draft
    ON training_plan_version (plan_id)
    WHERE status = 'DRAFT';

CREATE UNIQUE INDEX uq_training_plan_publish_idempotency
    ON training_plan_version (plan_id, publish_idempotency_key)
    WHERE publish_idempotency_key IS NOT NULL;

CREATE INDEX idx_training_plan_version_plan_status
    ON training_plan_version (plan_id, status, version_number DESC);

CREATE TABLE training_plan_day (
    id              UUID PRIMARY KEY,
    plan_version_id UUID         NOT NULL REFERENCES training_plan_version (id) ON DELETE CASCADE,
    ordinal         INTEGER      NOT NULL,
    name            VARCHAR(120) NOT NULL,
    notes           VARCHAR(500),
    CONSTRAINT chk_training_plan_day_ordinal CHECK (ordinal >= 1),
    CONSTRAINT uq_training_plan_day_ordinal UNIQUE (plan_version_id, ordinal)
);

CREATE INDEX idx_training_plan_day_version
    ON training_plan_day (plan_version_id, ordinal ASC);

CREATE TABLE training_prescribed_exercise (
    id               UUID PRIMARY KEY,
    plan_day_id      UUID    NOT NULL REFERENCES training_plan_day (id) ON DELETE CASCADE,
    exercise_id      UUID    NOT NULL REFERENCES training_exercise (id),
    ordinal          INTEGER NOT NULL,
    target_sets      INTEGER NOT NULL,
    rep_min          INTEGER,
    rep_max          INTEGER,
    duration_seconds INTEGER,
    rest_seconds     INTEGER,
    load_hint        VARCHAR(120),
    notes            VARCHAR(500),
    CONSTRAINT chk_training_prescribed_ordinal CHECK (ordinal >= 1),
    CONSTRAINT chk_training_prescribed_sets CHECK (target_sets >= 1 AND target_sets <= 30),
    CONSTRAINT chk_training_prescribed_rep_min CHECK (rep_min IS NULL OR (rep_min >= 0 AND rep_min <= 500)),
    CONSTRAINT chk_training_prescribed_rep_max CHECK (rep_max IS NULL OR (rep_max >= 0 AND rep_max <= 500)),
    CONSTRAINT chk_training_prescribed_rep_range CHECK (rep_min IS NULL OR rep_max IS NULL OR rep_min <= rep_max),
    CONSTRAINT chk_training_prescribed_duration CHECK (duration_seconds IS NULL OR (duration_seconds >= 1 AND duration_seconds <= 7200)),
    CONSTRAINT chk_training_prescribed_rest CHECK (rest_seconds IS NULL OR (rest_seconds >= 0 AND rest_seconds <= 1800)),
    CONSTRAINT uq_training_prescribed_ordinal UNIQUE (plan_day_id, ordinal)
);

CREATE INDEX idx_training_prescribed_day
    ON training_prescribed_exercise (plan_day_id, ordinal ASC);

CREATE TABLE training_plan_assignment (
    id              UUID PRIMARY KEY,
    student_id      UUID        NOT NULL REFERENCES identity_account (id),
    coach_id        UUID        NOT NULL REFERENCES identity_account (id),
    plan_version_id UUID        NOT NULL REFERENCES training_plan_version (id),
    status          VARCHAR(16) NOT NULL,
    valid_from      DATE        NOT NULL,
    valid_to        DATE,
    notes           VARCHAR(500),
    idempotency_key UUID,
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT chk_training_assignment_status CHECK (
        status IN ('ACTIVE', 'SUPERSEDED', 'REVOKED')
    ),
    CONSTRAINT chk_training_assignment_validity CHECK (
        valid_to IS NULL OR valid_to >= valid_from
    )
);

CREATE UNIQUE INDEX uq_training_assignment_idempotency
    ON training_plan_assignment (coach_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_training_assignment_student
    ON training_plan_assignment (student_id, status, valid_from DESC, id DESC);

CREATE INDEX idx_training_assignment_coach_student
    ON training_plan_assignment (coach_id, student_id, created_at DESC, id DESC);
