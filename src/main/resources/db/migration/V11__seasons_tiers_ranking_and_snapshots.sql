-- F11: Seasons, thematic rank tiers, opt-in participation, dense-rank scores, and immutable closing snapshots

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
            'HABIT_APPEAL_RESOLVED',
            'SEASON_CLOSED'
        )
    );

ALTER TABLE game_rule
    DROP CONSTRAINT IF EXISTS chk_game_rule_event_type;

ALTER TABLE game_rule
    ADD CONSTRAINT chk_game_rule_event_type CHECK (
        event_type IN (
            'WORKOUT_COMPLETED',
            'HABIT_APPROVED',
            'REFLECTION_RECORDED',
            'COURSE_COMPLETED',
            'LEVEL_UP',
            'SEASON_CLOSED'
        )
    );

CREATE TABLE season_period (
    id                    UUID PRIMARY KEY,
    code                  VARCHAR(64)  NOT NULL UNIQUE,
    title                 VARCHAR(160) NOT NULL,
    start_at              TIMESTAMPTZ  NOT NULL,
    end_at                TIMESTAMPTZ  NOT NULL,
    timezone              VARCHAR(64)  NOT NULL,
    review_window_hours   INTEGER      NOT NULL DEFAULT 48 CHECK (review_window_hours >= 0),
    rule_version          INTEGER      NOT NULL DEFAULT 1 CHECK (rule_version >= 1),
    reward_policy         VARCHAR(32)  NOT NULL DEFAULT 'NONE',
    status                VARCHAR(16)  NOT NULL,
    close_idempotency_key UUID,
    closing_started_at    TIMESTAMPTZ,
    closed_at             TIMESTAMPTZ,
    created_by            UUID REFERENCES identity_account (id),
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_season_period_window CHECK (end_at > start_at),
    CONSTRAINT chk_season_period_status CHECK (status IN ('SCHEDULED', 'ACTIVE', 'CLOSING', 'CLOSED')),
    CONSTRAINT chk_season_period_reward_policy CHECK (reward_policy IN ('NONE', 'TOP_TIERS_GC'))
);

CREATE INDEX idx_season_period_window
    ON season_period (start_at, end_at);

CREATE INDEX idx_season_period_status
    ON season_period (status, start_at DESC);

CREATE TABLE season_rank_tier (
    id        UUID PRIMARY KEY,
    season_id UUID        NOT NULL REFERENCES season_period (id) ON DELETE CASCADE,
    ordinal   INTEGER     NOT NULL CHECK (ordinal >= 1),
    name      VARCHAR(80) NOT NULL,
    min_score BIGINT      NOT NULL CHECK (min_score >= 0),
    reward_gc BIGINT      NOT NULL DEFAULT 0 CHECK (reward_gc >= 0),
    CONSTRAINT uq_season_rank_tier_ordinal UNIQUE (season_id, ordinal),
    CONSTRAINT uq_season_rank_tier_min_score UNIQUE (season_id, min_score)
);

CREATE TABLE season_participation (
    season_id      UUID        NOT NULL REFERENCES season_period (id) ON DELETE CASCADE,
    student_id     UUID        NOT NULL REFERENCES identity_account (id),
    display_handle VARCHAR(48) NOT NULL,
    opted_in       BOOLEAN     NOT NULL DEFAULT TRUE,
    opted_in_at    TIMESTAMPTZ NOT NULL,
    opted_out_at   TIMESTAMPTZ,
    updated_at     TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (season_id, student_id)
);

CREATE INDEX idx_season_participation_opted_in
    ON season_participation (season_id, opted_in)
    WHERE opted_in = TRUE;

CREATE TABLE season_score (
    season_id  UUID        NOT NULL REFERENCES season_period (id) ON DELETE CASCADE,
    student_id UUID        NOT NULL REFERENCES identity_account (id),
    points     BIGINT      NOT NULL DEFAULT 0 CHECK (points >= 0),
    updated_at TIMESTAMPTZ NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (season_id, student_id)
);

CREATE INDEX idx_season_score_ranking
    ON season_score (season_id, points DESC, student_id ASC);

CREATE TABLE season_score_event (
    id                    UUID PRIMARY KEY,
    season_id             UUID        NOT NULL REFERENCES season_period (id) ON DELETE CASCADE,
    student_id            UUID        NOT NULL REFERENCES identity_account (id),
    ledger_entry_id       UUID        NOT NULL,
    delta                 BIGINT      NOT NULL CHECK (delta <> 0),
    occurred_at           TIMESTAMPTZ NOT NULL,
    post_close_adjustment BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at            TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_season_score_event_entry UNIQUE (season_id, ledger_entry_id)
);

CREATE INDEX idx_season_score_event_student
    ON season_score_event (season_id, student_id, occurred_at DESC);

CREATE TABLE season_snapshot (
    id                     UUID PRIMARY KEY,
    season_id              UUID        NOT NULL REFERENCES season_period (id) ON DELETE CASCADE,
    student_id             UUID        NOT NULL REFERENCES identity_account (id),
    display_handle         VARCHAR(48) NOT NULL,
    dense_rank             INTEGER     NOT NULL CHECK (dense_rank >= 1),
    points                 BIGINT      NOT NULL CHECK (points >= 0),
    tier_name              VARCHAR(80) NOT NULL,
    level_snapshot         INTEGER     NOT NULL CHECK (level_snapshot >= 1),
    reward_gc_awarded      BIGINT      NOT NULL DEFAULT 0 CHECK (reward_gc_awarded >= 0),
    reward_policy_snapshot VARCHAR(32) NOT NULL,
    rule_version_snapshot  INTEGER     NOT NULL CHECK (rule_version_snapshot >= 1),
    created_at             TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_season_snapshot_student UNIQUE (season_id, student_id)
);

CREATE INDEX idx_season_snapshot_rank
    ON season_snapshot (season_id, dense_rank ASC, student_id ASC);
