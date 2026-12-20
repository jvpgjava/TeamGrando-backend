CREATE TABLE progression_exercise_daily (
    student_id            UUID          NOT NULL REFERENCES identity_account (id),
    exercise_id           UUID          NOT NULL REFERENCES training_exercise (id),
    metric_date           DATE          NOT NULL,
    modality              VARCHAR(32)   NOT NULL,
    completed_sessions    INTEGER       NOT NULL CHECK (completed_sessions >= 0),
    valid_sets            INTEGER       NOT NULL CHECK (valid_sets >= 0),
    missing_load_sets     INTEGER       NOT NULL DEFAULT 0 CHECK (missing_load_sets >= 0),
    volume_kg             NUMERIC(12,2),
    best_load_kg          NUMERIC(8,2),
    best_load_reps        INTEGER,
    best_reps             INTEGER,
    best_reps_load_kg     NUMERIC(8,2),
    best_duration_seconds INTEGER,
    rebuilt_at            TIMESTAMPTZ   NOT NULL,
    PRIMARY KEY (student_id, exercise_id, metric_date)
);

CREATE INDEX idx_progression_daily_student_exercise_date
    ON progression_exercise_daily (student_id, exercise_id, metric_date DESC);

CREATE INDEX idx_progression_daily_student_date
    ON progression_exercise_daily (student_id, metric_date DESC);

CREATE TABLE progression_rebuild_job (
    id              UUID PRIMARY KEY,
    student_id      UUID         NOT NULL REFERENCES identity_account (id),
    session_id      UUID,
    source_event_id UUID,
    status          VARCHAR(16)  NOT NULL,
    reason          VARCHAR(200) NOT NULL,
    started_at      TIMESTAMPTZ  NOT NULL,
    finished_at     TIMESTAMPTZ,
    CONSTRAINT chk_progression_rebuild_status CHECK (
        status IN ('COMPLETED', 'FAILED')
    )
);

CREATE UNIQUE INDEX uq_progression_rebuild_source_event
    ON progression_rebuild_job (source_event_id)
    WHERE source_event_id IS NOT NULL;

CREATE INDEX idx_progression_rebuild_student
    ON progression_rebuild_job (student_id, started_at DESC);
