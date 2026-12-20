ALTER TABLE notification_item
    DROP CONSTRAINT IF EXISTS notification_item_type_check;

ALTER TABLE notification_item
    ADD CONSTRAINT notification_item_type_check CHECK (
        type IN (
            'ACCOUNT_ACTIVATED',
            'ASSET_READY',
            'ASSET_REJECTED',
            'SYSTEM_SECURITY',
            'ECONOMY_REVERSAL'
        )
    );

CREATE TABLE game_account (
    student_id              UUID PRIMARY KEY REFERENCES identity_account (id),
    current_level           INTEGER     NOT NULL DEFAULT 1 CHECK (current_level >= 1),
    highest_level_achieved  INTEGER     NOT NULL DEFAULT 1 CHECK (highest_level_achieved >= 1),
    created_at              TIMESTAMPTZ NOT NULL,
    updated_at              TIMESTAMPTZ NOT NULL,
    version                 BIGINT      NOT NULL DEFAULT 0
);

CREATE TABLE game_balance (
    student_id  UUID        NOT NULL REFERENCES game_account (student_id),
    asset_type  VARCHAR(8)  NOT NULL,
    available   BIGINT      NOT NULL DEFAULT 0 CHECK (available >= 0),
    reserved    BIGINT      NOT NULL DEFAULT 0 CHECK (reserved >= 0),
    debt        BIGINT      NOT NULL DEFAULT 0 CHECK (debt >= 0),
    updated_at  TIMESTAMPTZ NOT NULL,
    version     BIGINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (student_id, asset_type),
    CONSTRAINT chk_game_balance_asset_type CHECK (asset_type IN ('XP', 'GC', 'PS'))
);

CREATE TABLE game_rule (
    id                      UUID PRIMARY KEY,
    event_type              VARCHAR(48)  NOT NULL,
    version_number          INTEGER      NOT NULL CHECK (version_number >= 1),
    status                  VARCHAR(16)  NOT NULL,
    xp_delta                INTEGER      NOT NULL CHECK (xp_delta >= 0),
    ps_delta                INTEGER      NOT NULL CHECK (ps_delta >= 0),
    gc_delta                INTEGER      NOT NULL CHECK (gc_delta >= 0),
    daily_cap               INTEGER CHECK (daily_cap IS NULL OR daily_cap >= 1),
    active_from             TIMESTAMPTZ,
    description             VARCHAR(300) NOT NULL,
    activate_idempotency_key UUID,
    created_by              UUID REFERENCES identity_account (id),
    created_at              TIMESTAMPTZ  NOT NULL,
    activated_at            TIMESTAMPTZ,
    CONSTRAINT chk_game_rule_status CHECK (status IN ('DRAFT', 'ACTIVE', 'SUPERSEDED')),
    CONSTRAINT chk_game_rule_event_type CHECK (
        event_type IN (
            'WORKOUT_COMPLETED',
            'HABIT_APPROVED',
            'REFLECTION_RECORDED',
            'COURSE_COMPLETED',
            'LEVEL_UP'
        )
    ),
    CONSTRAINT uq_game_rule_event_version UNIQUE (event_type, version_number)
);

CREATE UNIQUE INDEX uq_game_rule_single_active
    ON game_rule (event_type)
    WHERE status = 'ACTIVE';

CREATE UNIQUE INDEX uq_game_rule_activate_idem
    ON game_rule (id, activate_idempotency_key)
    WHERE activate_idempotency_key IS NOT NULL;

CREATE TABLE game_ledger_entry (
    id                   UUID PRIMARY KEY,
    student_id           UUID         NOT NULL REFERENCES game_account (student_id),
    asset_type           VARCHAR(8)   NOT NULL,
    delta                BIGINT       NOT NULL CHECK (delta <> 0),
    source_type          VARCHAR(48)  NOT NULL,
    source_id            VARCHAR(128) NOT NULL,
    rule_id              UUID REFERENCES game_rule (id),
    rule_version         INTEGER      NOT NULL CHECK (rule_version >= 1),
    reversal_of_entry_id UUID REFERENCES game_ledger_entry (id),
    actor_account_id     UUID REFERENCES identity_account (id),
    reason               VARCHAR(500) NOT NULL,
    idempotency_key      UUID,
    effective_date       DATE         NOT NULL,
    effective_at         TIMESTAMPTZ  NOT NULL,
    created_at           TIMESTAMPTZ  NOT NULL,
    CONSTRAINT chk_game_ledger_asset_type CHECK (asset_type IN ('XP', 'GC', 'PS'))
);

CREATE UNIQUE INDEX uq_game_ledger_award_source
    ON game_ledger_entry (student_id, asset_type, source_type, source_id, rule_version)
    WHERE reversal_of_entry_id IS NULL;

CREATE UNIQUE INDEX uq_game_ledger_reversal_idem
    ON game_ledger_entry (reversal_of_entry_id, idempotency_key)
    WHERE reversal_of_entry_id IS NOT NULL AND idempotency_key IS NOT NULL;

CREATE INDEX idx_game_ledger_student_effective
    ON game_ledger_entry (student_id, effective_at DESC, id DESC);

CREATE INDEX idx_game_ledger_student_cap
    ON game_ledger_entry (student_id, source_type, effective_date)
    WHERE reversal_of_entry_id IS NULL;

CREATE INDEX idx_game_ledger_reversal_of
    ON game_ledger_entry (reversal_of_entry_id)
    WHERE reversal_of_entry_id IS NOT NULL;

-- Baseline versioned v1 economy rules (configurable/activatable for future versions by OWNER)
INSERT INTO game_rule (
    id, event_type, version_number, status, xp_delta, ps_delta, gc_delta,
    daily_cap, active_from, description, created_at, activated_at
) VALUES
    ('11111111-1111-1111-1111-111111111101', 'WORKOUT_COMPLETED', 1, 'ACTIVE', 50, 10, 2, 1,
     '2026-01-01T00:00:00Z', 'Sessão de treino planejada concluída (limite 1 por dia elegível)',
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('11111111-1111-1111-1111-111111111102', 'HABIT_APPROVED', 1, 'ACTIVE', 10, 3, 1, 5,
     '2026-01-01T00:00:00Z', 'Check-in de hábito aprovado (teto diário global)',
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('11111111-1111-1111-1111-111111111103', 'REFLECTION_RECORDED', 1, 'ACTIVE', 5, 1, 1, 1,
     '2026-01-01T00:00:00Z', 'Registro/reflexão voluntária diária',
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('11111111-1111-1111-1111-111111111104', 'COURSE_COMPLETED', 1, 'ACTIVE', 100, 20, 5, NULL,
     '2026-01-01T00:00:00Z', 'Conclusão de curso verificada (1 por versão elegível)',
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('11111111-1111-1111-1111-111111111105', 'LEVEL_UP', 1, 'ACTIVE', 0, 0, 5, NULL,
     '2026-01-01T00:00:00Z', 'Bônus único de primeira obtenção de novo nível (sem farming)',
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z');
