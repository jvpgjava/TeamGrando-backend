-- F12: Rewards catalog, stock movements, and atomic Grando Coin redemptions (ADR-07 guarded; no PIX/cash)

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
            'SEASON_CLOSED',
            'REDEMPTION_UPDATED'
        )
    );

CREATE TABLE reward_product (
    id                UUID PRIMARY KEY,
    code              VARCHAR(64)   NOT NULL UNIQUE,
    title             VARCHAR(160)  NOT NULL,
    description       VARCHAR(1000) NOT NULL,
    kind              VARCHAR(32)   NOT NULL,
    price_gc          BIGINT        NOT NULL CHECK (price_gc > 0),
    stock_available   INTEGER       NOT NULL CHECK (stock_available >= 0),
    stock_reserved    INTEGER       NOT NULL DEFAULT 0 CHECK (stock_reserved >= 0),
    per_student_limit INTEGER CHECK (per_student_limit IS NULL OR per_student_limit >= 1),
    policy_version    VARCHAR(32)   NOT NULL,
    status            VARCHAR(16)   NOT NULL,
    valid_from        TIMESTAMPTZ,
    valid_to          TIMESTAMPTZ,
    created_by        UUID REFERENCES identity_account (id),
    created_at        TIMESTAMPTZ   NOT NULL,
    updated_at        TIMESTAMPTZ   NOT NULL,
    version           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT chk_reward_product_kind CHECK (
        kind IN ('DIGITAL_BENEFIT', 'INTERNAL_PERK', 'MERCH_PHYSICAL', 'PARTNER_VOUCHER')
    ),
    CONSTRAINT chk_reward_product_status CHECK (status IN ('DRAFT', 'ACTIVE', 'PAUSED', 'ARCHIVED')),
    CONSTRAINT chk_reward_product_validity CHECK (valid_to IS NULL OR valid_from IS NULL OR valid_to >= valid_from)
);

CREATE INDEX idx_reward_product_status
    ON reward_product (status, created_at DESC);

CREATE TABLE reward_redemption (
    id                       UUID PRIMARY KEY,
    student_id               UUID         NOT NULL REFERENCES identity_account (id),
    product_id               UUID         NOT NULL REFERENCES reward_product (id),
    product_code_snapshot    VARCHAR(64)  NOT NULL,
    product_title_snapshot   VARCHAR(160) NOT NULL,
    product_kind_snapshot    VARCHAR(32)  NOT NULL,
    policy_version_snapshot  VARCHAR(32)  NOT NULL,
    quantity                 INTEGER      NOT NULL CHECK (quantity >= 1),
    unit_price_gc_snapshot   BIGINT       NOT NULL CHECK (unit_price_gc_snapshot > 0),
    total_cost_gc_snapshot   BIGINT       NOT NULL CHECK (total_cost_gc_snapshot > 0),
    status                   VARCHAR(16)  NOT NULL,
    decision_reason          VARCHAR(500),
    fulfillment_ref_masked   VARCHAR(120),
    decided_by               UUID REFERENCES identity_account (id),
    idempotency_key          UUID         NOT NULL,
    last_transition_idem_key UUID,
    created_at               TIMESTAMPTZ  NOT NULL,
    updated_at               TIMESTAMPTZ  NOT NULL,
    decided_at               TIMESTAMPTZ,
    fulfilled_at             TIMESTAMPTZ,
    version                  BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_reward_redemption_status CHECK (
        status IN ('RESERVED', 'APPROVED', 'FULFILLED', 'REJECTED', 'CANCELLED', 'FAILED')
    ),
    CONSTRAINT uq_reward_redemption_student_idem UNIQUE (student_id, idempotency_key)
);

CREATE INDEX idx_reward_redemption_student_created
    ON reward_redemption (student_id, created_at DESC, id DESC);

CREATE INDEX idx_reward_redemption_status_created
    ON reward_redemption (status, created_at DESC, id DESC);

CREATE TABLE reward_stock_movement (
    id              UUID PRIMARY KEY,
    product_id      UUID         NOT NULL REFERENCES reward_product (id),
    redemption_id   UUID REFERENCES reward_redemption (id),
    movement_type   VARCHAR(24)  NOT NULL,
    delta_available INTEGER      NOT NULL,
    delta_reserved  INTEGER      NOT NULL,
    actor_id        UUID REFERENCES identity_account (id),
    reason          VARCHAR(300) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT chk_reward_stock_movement_type CHECK (
        movement_type IN ('INITIAL_STOCK', 'ADJUSTMENT', 'RESERVE', 'RELEASE', 'FULFILL_CONSUME')
    )
);

CREATE INDEX idx_reward_stock_movement_product
    ON reward_stock_movement (product_id, created_at DESC);
