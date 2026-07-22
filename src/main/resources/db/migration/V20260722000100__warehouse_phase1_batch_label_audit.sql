-- Phase 1: BY_QUANTITY batch label audit foundation
-- - Track usable/lost quantity at import batch level.
-- - Let BY_QUANTITY audit session items point to a batch.
-- - Add scan log table for future Excel scan imports / continuous scan flows.

ALTER TABLE import_batches
    ADD COLUMN IF NOT EXISTS usable_quantity INT,
    ADD COLUMN IF NOT EXISTS lost_quantity   INT NOT NULL DEFAULT 0;

UPDATE import_batches
SET usable_quantity = quantity
WHERE usable_quantity IS NULL;

ALTER TABLE import_batches
    ALTER COLUMN usable_quantity SET NOT NULL,
    ADD CONSTRAINT chk_import_batches_phase1_quantities
        CHECK (
            quantity >= 0
            AND usable_quantity >= 0
            AND lost_quantity >= 0
            AND usable_quantity + lost_quantity <= quantity
        );

ALTER TABLE audit_session_items
    ADD COLUMN IF NOT EXISTS batch_id UUID;

ALTER TABLE audit_session_items
    ADD CONSTRAINT fk_asi_batch
        FOREIGN KEY (batch_id) REFERENCES import_batches(id)
        ON DELETE RESTRICT ON UPDATE CASCADE;

CREATE UNIQUE INDEX IF NOT EXISTS uq_asi_session_batch
    ON audit_session_items(session_id, batch_id)
    WHERE batch_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_asi_batch
    ON audit_session_items(batch_id)
    WHERE batch_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS audit_session_scans (
    id                    UUID        NOT NULL DEFAULT uuid_generate_v4(),
    audit_session_id      UUID        NOT NULL,
    audit_session_item_id UUID        NOT NULL,
    equipment_id          UUID        NOT NULL,
    label_no              VARCHAR(10),
    label_code            VARCHAR(100) NOT NULL,
    scan_result           VARCHAR(30)  NOT NULL
        CHECK (scan_result IN (
            'VALID',
            'DUPLICATE',
            'MISSING',
            'UNKNOWN',
            'WRONG_BATCH',
            'OUT_OF_RANGE',
            'INVALID_FORMAT',
            'INVALID_TYPE'
        )),
    scanned_by            UUID,
    scanned_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_ass_session
        FOREIGN KEY (audit_session_id) REFERENCES audit_sessions(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_ass_item
        FOREIGN KEY (audit_session_item_id) REFERENCES audit_session_items(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_ass_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_ass_scanned_by
        FOREIGN KEY (scanned_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_ass_session_result
    ON audit_session_scans(audit_session_id, scan_result);

CREATE INDEX IF NOT EXISTS idx_ass_item
    ON audit_session_scans(audit_session_item_id);

-- Allow duplicate attempts to be logged, but only one VALID scan per label in a session.
CREATE UNIQUE INDEX IF NOT EXISTS uq_ass_valid_label_per_session
    ON audit_session_scans(audit_session_id, label_code)
    WHERE scan_result = 'VALID';

COMMENT ON COLUMN import_batches.usable_quantity IS 'Phase 1 BY_QUANTITY: số lượng còn dùng được trong lô';
COMMENT ON COLUMN import_batches.lost_quantity   IS 'Phase 1 BY_QUANTITY: số lượng đã xác nhận mất sau kiểm kê';
COMMENT ON COLUMN audit_session_items.batch_id   IS 'NOT NULL với BY_QUANTITY batch-audit item; NULL với BY_SERIAL hoặc legacy quantity item';
COMMENT ON TABLE audit_session_scans             IS 'Scan/import log cho mã tem kiểm kê BY_QUANTITY trong một audit session';
