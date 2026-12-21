-- F10: Optional body measurements, private personal goals, reflections, and granular shared health summary

CREATE TABLE health_measurement (
    id            UUID PRIMARY KEY,
    student_id    UUID         NOT NULL REFERENCES identity_account (id),
    taken_at      TIMESTAMPTZ  NOT NULL,
    local_date    DATE         NOT NULL,
    timezone      VARCHAR(64)  NOT NULL,
    weight_kg     NUMERIC(6, 2) CHECK (weight_kg IS NULL OR (weight_kg > 0 AND weight_kg <= 500)),
    height_cm     NUMERIC(6, 2) CHECK (height_cm IS NULL OR (height_cm >= 40 AND height_cm <= 280)),
    body_fat_pct  NUMERIC(5, 2) CHECK (body_fat_pct IS NULL OR (body_fat_pct >= 1 AND body_fat_pct <= 75)),
    lean_mass_kg  NUMERIC(6, 2) CHECK (lean_mass_kg IS NULL OR (lean_mass_kg > 0 AND lean_mass_kg <= 300)),
    waist_cm      NUMERIC(6, 2) CHECK (waist_cm IS NULL OR (waist_cm >= 20 AND waist_cm <= 300)),
    method        VARCHAR(64),
    source        VARCHAR(32)  NOT NULL,
    shared_fields VARCHAR(160),
    note          VARCHAR(500),
    deleted_at    TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL,
    updated_at    TIMESTAMPTZ  NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_health_measurement_source CHECK (source IN ('MANUAL', 'DEVICE_SYNC', 'CLINICAL_EVALUATION'))
);

CREATE INDEX idx_health_measurement_student_taken
    ON health_measurement (student_id, taken_at DESC, id DESC)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_health_measurement_student_date
    ON health_measurement (student_id, local_date DESC, taken_at DESC)
    WHERE deleted_at IS NULL;

CREATE TABLE health_goal (
    id                   UUID PRIMARY KEY,
    student_id           UUID          NOT NULL REFERENCES identity_account (id),
    kind                 VARCHAR(32)   NOT NULL,
    title                VARCHAR(160)  NOT NULL,
    private_target_value NUMERIC(10, 2) CHECK (private_target_value IS NULL OR private_target_value >= 0),
    unit                 VARCHAR(24),
    status               VARCHAR(16)   NOT NULL,
    start_date           DATE          NOT NULL,
    target_date          DATE,
    note                 VARCHAR(500),
    created_at           TIMESTAMPTZ   NOT NULL,
    updated_at           TIMESTAMPTZ   NOT NULL,
    version              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT chk_health_goal_kind CHECK (
        kind IN ('WEIGHT_KG', 'BODY_FAT_PCT', 'LEAN_MASS_KG', 'WAIST_CM', 'ROUTINE_CONSISTENCY', 'ENERGY_WELLBEING', 'CUSTOM')
    ),
    CONSTRAINT chk_health_goal_status CHECK (status IN ('ACTIVE', 'PAUSED', 'COMPLETED', 'ARCHIVED')),
    CONSTRAINT chk_health_goal_dates CHECK (target_date IS NULL OR target_date >= start_date)
);

CREATE INDEX idx_health_goal_student_created
    ON health_goal (student_id, created_at DESC);

CREATE TABLE health_goal_reflection (
    id                     UUID PRIMARY KEY,
    goal_id                UUID          NOT NULL REFERENCES health_goal (id) ON DELETE CASCADE,
    student_id             UUID          NOT NULL REFERENCES identity_account (id),
    reflection_date        DATE          NOT NULL,
    note                   VARCHAR(1000) NOT NULL,
    mood_tag               VARCHAR(32),
    request_neutral_credit BOOLEAN       NOT NULL DEFAULT FALSE,
    idempotency_key        UUID          NOT NULL,
    created_at             TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_health_goal_reflection_idem UNIQUE (goal_id, idempotency_key)
);

CREATE INDEX idx_health_goal_reflection_goal_date
    ON health_goal_reflection (goal_id, reflection_date DESC, created_at DESC);
