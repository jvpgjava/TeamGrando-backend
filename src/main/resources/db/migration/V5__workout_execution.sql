CREATE TABLE training_workout_session (
    id                    UUID PRIMARY KEY,
    student_id            UUID         NOT NULL REFERENCES identity_account (id),
    assignment_id         UUID         NOT NULL REFERENCES training_plan_assignment (id),
    plan_version_id       UUID         NOT NULL REFERENCES training_plan_version (id),
    plan_day_id           UUID         NOT NULL REFERENCES training_plan_day (id),
    status                VARCHAR(16)  NOT NULL,
    started_at            TIMESTAMPTZ  NOT NULL,
    finished_at           TIMESTAMPTZ,
    client_id             UUID         NOT NULL,
    start_idempotency_key UUID,
    close_idempotency_key UUID,
    cancel_reason         VARCHAR(500),
    notes                 VARCHAR(1000),
    revision              INTEGER      NOT NULL DEFAULT 1,
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_workout_session_status CHECK (
        status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELED')
    ),
    CONSTRAINT chk_workout_session_revision CHECK (revision >= 1),
    CONSTRAINT chk_workout_session_finished CHECK (
        finished_at IS NULL OR finished_at >= started_at
    ),
    CONSTRAINT uq_workout_session_student_client UNIQUE (student_id, client_id)
);

CREATE UNIQUE INDEX uq_workout_session_start_idempotency
    ON training_workout_session (student_id, start_idempotency_key)
    WHERE start_idempotency_key IS NOT NULL;

CREATE INDEX idx_workout_session_student_started
    ON training_workout_session (student_id, started_at DESC, id DESC);

CREATE INDEX idx_workout_session_student_finished
    ON training_workout_session (student_id, finished_at DESC, id DESC);

CREATE TABLE training_workout_set (
    id                     UUID PRIMARY KEY,
    session_id             UUID         NOT NULL REFERENCES training_workout_session (id),
    prescribed_exercise_id UUID         NOT NULL REFERENCES training_prescribed_exercise (id),
    exercise_id            UUID         NOT NULL REFERENCES training_exercise (id),
    ordinal                INTEGER      NOT NULL,
    reps                   INTEGER,
    load_kg                NUMERIC(8,2),
    load_mode              VARCHAR(24)  NOT NULL,
    duration_seconds       INTEGER,
    rpe                    NUMERIC(3,1),
    warmup                 BOOLEAN      NOT NULL DEFAULT FALSE,
    skipped                BOOLEAN      NOT NULL DEFAULT FALSE,
    skip_reason            VARCHAR(300),
    note                   VARCHAR(500),
    client_id              UUID         NOT NULL,
    idempotency_key        UUID,
    deleted_at             TIMESTAMPTZ,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    version                BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_workout_set_ordinal CHECK (ordinal >= 1 AND ordinal <= 50),
    CONSTRAINT chk_workout_set_reps CHECK (reps IS NULL OR (reps >= 0 AND reps <= 500)),
    CONSTRAINT chk_workout_set_load CHECK (load_kg IS NULL OR (load_kg >= 0 AND load_kg <= 2000)),
    CONSTRAINT chk_workout_set_load_mode CHECK (
        load_mode IN ('TOTAL', 'PER_SIDE', 'BODYWEIGHT_ONLY', 'ASSISTED')
    ),
    CONSTRAINT chk_workout_set_duration CHECK (
        duration_seconds IS NULL OR (duration_seconds >= 0 AND duration_seconds <= 7200)
    ),
    CONSTRAINT chk_workout_set_rpe CHECK (rpe IS NULL OR (rpe >= 1.0 AND rpe <= 10.0)),
    CONSTRAINT uq_workout_set_session_client UNIQUE (session_id, client_id)
);

CREATE UNIQUE INDEX uq_workout_set_active_ordinal
    ON training_workout_set (session_id, prescribed_exercise_id, ordinal)
    WHERE deleted_at IS NULL;

CREATE UNIQUE INDEX uq_workout_set_idempotency
    ON training_workout_set (session_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_workout_set_session
    ON training_workout_set (session_id, prescribed_exercise_id, ordinal ASC);

CREATE INDEX idx_workout_set_exercise_session
    ON training_workout_set (exercise_id, session_id);

CREATE TABLE training_workout_correction (
    id               UUID PRIMARY KEY,
    session_id       UUID         NOT NULL REFERENCES training_workout_session (id),
    actor_account_id UUID         NOT NULL REFERENCES identity_account (id),
    revision         INTEGER      NOT NULL,
    reason           VARCHAR(500) NOT NULL,
    idempotency_key  UUID         NOT NULL,
    changes_json     TEXT         NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    CONSTRAINT chk_workout_correction_revision CHECK (revision >= 2),
    CONSTRAINT uq_workout_correction_idempotency UNIQUE (session_id, idempotency_key),
    CONSTRAINT uq_workout_correction_revision UNIQUE (session_id, revision)
);

CREATE INDEX idx_workout_correction_session
    ON training_workout_correction (session_id, revision DESC);
