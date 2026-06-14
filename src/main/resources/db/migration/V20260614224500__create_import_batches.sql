CREATE TABLE import_batches (
    id                  UUID        NOT NULL DEFAULT uuid_generate_v4(),
    equipment_id        UUID        NOT NULL REFERENCES equipments(id) ON DELETE CASCADE,
    batch_code          VARCHAR(50) NOT NULL,
    quantity            INT         NOT NULL,
    warranty_expires_at TIMESTAMPTZ,
    supplier            VARCHAR(200),
    note                TEXT,
    imported_by         UUID        REFERENCES users(id) ON DELETE SET NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (id)
);

ALTER TABLE equipment_skus
    ADD COLUMN batch_id UUID REFERENCES import_batches(id) ON DELETE SET NULL;
