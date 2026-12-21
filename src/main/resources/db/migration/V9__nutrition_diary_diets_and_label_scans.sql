-- F09: Nutrition food catalog, label scan OCR contract, meal diary snapshots, and versioned diet plans

CREATE TABLE nutrition_food (
    id               UUID PRIMARY KEY,
    code             VARCHAR(64),
    name             VARCHAR(160)   NOT NULL,
    brand            VARCHAR(120),
    source           VARCHAR(32)    NOT NULL,
    base_unit        VARCHAR(16)    NOT NULL,
    base_amount      NUMERIC(12, 3) NOT NULL CHECK (base_amount > 0),
    density_g_per_ml NUMERIC(10, 4) CHECK (density_g_per_ml IS NULL OR density_g_per_ml > 0),
    energy_kcal      NUMERIC(12, 3) CHECK (energy_kcal IS NULL OR energy_kcal >= 0),
    protein_g        NUMERIC(12, 3) CHECK (protein_g IS NULL OR protein_g >= 0),
    carbs_g          NUMERIC(12, 3) CHECK (carbs_g IS NULL OR carbs_g >= 0),
    fat_g            NUMERIC(12, 3) CHECK (fat_g IS NULL OR fat_g >= 0),
    fiber_g          NUMERIC(12, 3) CHECK (fiber_g IS NULL OR fiber_g >= 0),
    sodium_mg        NUMERIC(12, 3) CHECK (sodium_mg IS NULL OR sodium_mg >= 0),
    created_by       UUID REFERENCES identity_account (id),
    created_at       TIMESTAMPTZ    NOT NULL,
    updated_at       TIMESTAMPTZ    NOT NULL,
    CONSTRAINT chk_nutrition_food_source CHECK (source IN ('CATALOG', 'LABEL_SCAN', 'MANUAL')),
    CONSTRAINT chk_nutrition_food_unit CHECK (base_unit IN ('GRAM', 'MILLILITER', 'UNIT'))
);

CREATE UNIQUE INDEX uq_nutrition_food_code
    ON nutrition_food (code)
    WHERE code IS NOT NULL;

CREATE INDEX idx_nutrition_food_name
    ON nutrition_food (LOWER(name), id);

-- Baseline generic catalog foods (values per 100g/100ml; NULL explicitly represents unknown nutrients)
INSERT INTO nutrition_food (
    id, code, name, brand, source, base_unit, base_amount, density_g_per_ml,
    energy_kcal, protein_g, carbs_g, fat_g, fiber_g, sodium_mg, created_by, created_at, updated_at
) VALUES
    ('33333333-3333-3333-3333-333333333301', 'AVEIA_FLOCOS', 'Aveia em flocos', 'Genérico', 'CATALOG',
     'GRAM', 100.000, NULL, 389.000, 16.900, 66.300, 6.900, 10.600, 2.000, NULL,
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('33333333-3333-3333-3333-333333333302', 'PEITO_FRANGO_GRELHADO', 'Peito de frango grelhado', 'Genérico', 'CATALOG',
     'GRAM', 100.000, NULL, 165.000, 31.000, 0.000, 3.600, NULL, 74.000, NULL,
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('33333333-3333-3333-3333-333333333303', 'ARROZ_INTEGRAL_COZIDO', 'Arroz integral cozido', 'Genérico', 'CATALOG',
     'GRAM', 100.000, NULL, 124.000, 2.600, 25.800, 1.000, 2.700, 1.000, NULL,
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('33333333-3333-3333-3333-333333333304', 'LEITE_INTEGRAL', 'Leite integral', 'Genérico', 'CATALOG',
     'MILLILITER', 100.000, 1.0300, 61.000, 3.200, 4.800, 3.300, NULL, 44.000, NULL,
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z'),
    ('33333333-3333-3333-3333-333333333305', 'OVO_GALINHA_COZIDO', 'Ovo de galinha cozido', 'Genérico', 'CATALOG',
     'UNIT', 1.000, NULL, 78.000, 6.300, 0.600, 5.300, 0.000, 62.000, NULL,
     '2026-01-01T00:00:00Z', '2026-01-01T00:00:00Z');

CREATE TABLE nutrition_label_scan (
    id                      UUID PRIMARY KEY,
    student_id              UUID           NOT NULL REFERENCES identity_account (id),
    asset_id                UUID           REFERENCES media_asset (id),
    status                  VARCHAR(32)    NOT NULL,
    provider_name           VARCHAR(64)    NOT NULL,
    parsed_food_name        VARCHAR(160),
    parsed_brand            VARCHAR(120),
    parsed_base_unit        VARCHAR(16),
    parsed_base_amount      NUMERIC(12, 3) CHECK (parsed_base_amount IS NULL OR parsed_base_amount > 0),
    parsed_density_g_per_ml NUMERIC(10, 4) CHECK (parsed_density_g_per_ml IS NULL OR parsed_density_g_per_ml > 0),
    parsed_energy_kcal      NUMERIC(12, 3) CHECK (parsed_energy_kcal IS NULL OR parsed_energy_kcal >= 0),
    parsed_protein_g        NUMERIC(12, 3) CHECK (parsed_protein_g IS NULL OR parsed_protein_g >= 0),
    parsed_carbs_g          NUMERIC(12, 3) CHECK (parsed_carbs_g IS NULL OR parsed_carbs_g >= 0),
    parsed_fat_g            NUMERIC(12, 3) CHECK (parsed_fat_g IS NULL OR parsed_fat_g >= 0),
    parsed_fiber_g          NUMERIC(12, 3) CHECK (parsed_fiber_g IS NULL OR parsed_fiber_g >= 0),
    parsed_sodium_mg        NUMERIC(12, 3) CHECK (parsed_sodium_mg IS NULL OR parsed_sodium_mg >= 0),
    confidence              NUMERIC(5, 4)  CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1)),
    confirmed_food_id       UUID           REFERENCES nutrition_food (id),
    idempotency_key         UUID           NOT NULL,
    confirm_idempotency_key UUID,
    created_at              TIMESTAMPTZ    NOT NULL,
    confirmed_at            TIMESTAMPTZ,
    updated_at              TIMESTAMPTZ    NOT NULL,
    CONSTRAINT chk_nutrition_label_scan_status CHECK (
        status IN ('PENDING', 'PARSED_UNCONFIRMED', 'MANUAL_REQUIRED', 'CONFIRMED', 'DISCARDED')
    ),
    CONSTRAINT chk_nutrition_label_scan_unit CHECK (
        parsed_base_unit IS NULL OR parsed_base_unit IN ('GRAM', 'MILLILITER', 'UNIT')
    ),
    CONSTRAINT uq_nutrition_label_scan_idem UNIQUE (student_id, idempotency_key)
);

CREATE UNIQUE INDEX uq_nutrition_label_scan_confirm_idem
    ON nutrition_label_scan (id, confirm_idempotency_key)
    WHERE confirm_idempotency_key IS NOT NULL;

CREATE TABLE nutrition_meal_log (
    id                        UUID PRIMARY KEY,
    student_id                UUID           NOT NULL REFERENCES identity_account (id),
    local_date                DATE           NOT NULL,
    timezone                  VARCHAR(64)    NOT NULL,
    meal_slot                 VARCHAR(24)    NOT NULL,
    food_id                   UUID           REFERENCES nutrition_food (id),
    snapshot_food_name        VARCHAR(160)   NOT NULL,
    snapshot_brand            VARCHAR(120),
    snapshot_source           VARCHAR(32)    NOT NULL,
    snapshot_base_unit        VARCHAR(16)    NOT NULL,
    snapshot_base_amount      NUMERIC(12, 3) NOT NULL CHECK (snapshot_base_amount > 0),
    snapshot_density_g_per_ml NUMERIC(10, 4) CHECK (snapshot_density_g_per_ml IS NULL OR snapshot_density_g_per_ml > 0),
    snapshot_energy_kcal      NUMERIC(12, 3) CHECK (snapshot_energy_kcal IS NULL OR snapshot_energy_kcal >= 0),
    snapshot_protein_g        NUMERIC(12, 3) CHECK (snapshot_protein_g IS NULL OR snapshot_protein_g >= 0),
    snapshot_carbs_g          NUMERIC(12, 3) CHECK (snapshot_carbs_g IS NULL OR snapshot_carbs_g >= 0),
    snapshot_fat_g            NUMERIC(12, 3) CHECK (snapshot_fat_g IS NULL OR snapshot_fat_g >= 0),
    snapshot_fiber_g          NUMERIC(12, 3) CHECK (snapshot_fiber_g IS NULL OR snapshot_fiber_g >= 0),
    snapshot_sodium_mg        NUMERIC(12, 3) CHECK (snapshot_sodium_mg IS NULL OR snapshot_sodium_mg >= 0),
    consumed_amount           NUMERIC(12, 3) NOT NULL CHECK (consumed_amount > 0),
    consumed_unit             VARCHAR(16)    NOT NULL,
    calc_energy_kcal          NUMERIC(12, 2) CHECK (calc_energy_kcal IS NULL OR calc_energy_kcal >= 0),
    calc_protein_g            NUMERIC(12, 2) CHECK (calc_protein_g IS NULL OR calc_protein_g >= 0),
    calc_carbs_g              NUMERIC(12, 2) CHECK (calc_carbs_g IS NULL OR calc_carbs_g >= 0),
    calc_fat_g                NUMERIC(12, 2) CHECK (calc_fat_g IS NULL OR calc_fat_g >= 0),
    calc_fiber_g              NUMERIC(12, 2) CHECK (calc_fiber_g IS NULL OR calc_fiber_g >= 0),
    calc_sodium_mg            NUMERIC(12, 2) CHECK (calc_sodium_mg IS NULL OR calc_sodium_mg >= 0),
    note                      VARCHAR(500),
    voluntary_reflection      BOOLEAN        NOT NULL DEFAULT FALSE,
    deleted_at                TIMESTAMPTZ,
    created_at                TIMESTAMPTZ    NOT NULL,
    updated_at                TIMESTAMPTZ    NOT NULL,
    version                   BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT chk_nutrition_meal_slot CHECK (meal_slot IN ('BREAKFAST', 'LUNCH', 'DINNER', 'SNACK', 'OTHER')),
    CONSTRAINT chk_nutrition_meal_snapshot_source CHECK (snapshot_source IN ('CATALOG', 'LABEL_SCAN', 'MANUAL')),
    CONSTRAINT chk_nutrition_meal_base_unit CHECK (snapshot_base_unit IN ('GRAM', 'MILLILITER', 'UNIT')),
    CONSTRAINT chk_nutrition_meal_consumed_unit CHECK (consumed_unit IN ('GRAM', 'MILLILITER', 'UNIT'))
);

CREATE INDEX idx_nutrition_meal_log_student_date
    ON nutrition_meal_log (student_id, local_date DESC, created_at DESC, id DESC)
    WHERE deleted_at IS NULL;

CREATE TABLE nutrition_diet_plan (
    id                    UUID PRIMARY KEY,
    student_id            UUID         NOT NULL REFERENCES identity_account (id),
    nutritionist_id       UUID         NOT NULL REFERENCES identity_account (id),
    professional_registry VARCHAR(64)  NOT NULL,
    title                 VARCHAR(160) NOT NULL,
    notes                 VARCHAR(1000),
    source                VARCHAR(32)  NOT NULL,
    version_number        INTEGER      NOT NULL CHECK (version_number >= 1),
    status                VARCHAR(16)  NOT NULL,
    valid_from            DATE         NOT NULL,
    valid_to              DATE,
    publish_idempotency_key UUID,
    published_at          TIMESTAMPTZ,
    revoked_at            TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_nutrition_diet_plan_source CHECK (source IN ('PROFESSIONAL_PRESCRIPTION')),
    CONSTRAINT chk_nutrition_diet_plan_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'REVOKED')),
    CONSTRAINT chk_nutrition_diet_plan_dates CHECK (valid_to IS NULL OR valid_to >= valid_from),
    CONSTRAINT uq_nutrition_diet_plan_student_ver UNIQUE (student_id, version_number)
);

CREATE UNIQUE INDEX uq_nutrition_diet_plan_publish_idem
    ON nutrition_diet_plan (id, publish_idempotency_key)
    WHERE publish_idempotency_key IS NOT NULL;

CREATE INDEX idx_nutrition_diet_plan_student_status
    ON nutrition_diet_plan (student_id, status, version_number DESC);

CREATE TABLE nutrition_diet_item (
    id           UUID PRIMARY KEY,
    diet_plan_id UUID           NOT NULL REFERENCES nutrition_diet_plan (id) ON DELETE CASCADE,
    ordinal      INTEGER        NOT NULL CHECK (ordinal >= 1),
    meal_slot    VARCHAR(24)    NOT NULL,
    food_name    VARCHAR(160)   NOT NULL,
    amount       NUMERIC(12, 3) NOT NULL CHECK (amount > 0),
    unit         VARCHAR(16)    NOT NULL,
    energy_kcal  NUMERIC(12, 2) CHECK (energy_kcal IS NULL OR energy_kcal >= 0),
    protein_g    NUMERIC(12, 2) CHECK (protein_g IS NULL OR protein_g >= 0),
    carbs_g      NUMERIC(12, 2) CHECK (carbs_g IS NULL OR carbs_g >= 0),
    fat_g        NUMERIC(12, 2) CHECK (fat_g IS NULL OR fat_g >= 0),
    notes        VARCHAR(400),
    CONSTRAINT chk_nutrition_diet_item_slot CHECK (meal_slot IN ('BREAKFAST', 'LUNCH', 'DINNER', 'SNACK', 'OTHER')),
    CONSTRAINT chk_nutrition_diet_item_unit CHECK (unit IN ('GRAM', 'MILLILITER', 'UNIT')),
    CONSTRAINT uq_nutrition_diet_item_ordinal UNIQUE (diet_plan_id, ordinal)
);
