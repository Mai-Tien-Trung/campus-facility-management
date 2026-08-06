-- Repair schema drift for overdue borrow workflow.
-- Some databases may have code that expects the overdue workflow while the
-- original V20260720000000 migration was not applied to the live schema.

ALTER TABLE borrow_requests DROP CONSTRAINT IF EXISTS borrow_requests_status_check;
ALTER TABLE borrow_requests ADD CONSTRAINT borrow_requests_status_check
    CHECK (status IN (
        'DRAFT',
        'PENDING',
        'APPROVED',
        'REJECTED',
        'BORROWED',
        'NOT_COLLECTED',
        'OVERDUE',
        'RETURNING',
        'RETURNED',
        'CANCELLED'
    ));

COMMENT ON COLUMN borrow_requests.status IS
    'DRAFT | PENDING | APPROVED | REJECTED | BORROWED | NOT_COLLECTED | OVERDUE | RETURNING | RETURNED | CANCELLED';

ALTER TABLE borrow_requests
    ADD COLUMN IF NOT EXISTS overdue_at TIMESTAMPTZ;

COMMENT ON COLUMN borrow_requests.overdue_at IS
    'Timestamp when a borrow request is marked OVERDUE.';

CREATE TABLE IF NOT EXISTS asset_handover_requests (
    id                  UUID        NOT NULL DEFAULT gen_random_uuid(),
    from_borrow_id      UUID        NOT NULL REFERENCES borrow_requests(id),
    to_borrow_id        UUID        NOT NULL REFERENCES borrow_requests(id),
    from_detail_id      UUID        NOT NULL REFERENCES borrow_request_lines(id),
    to_detail_id        UUID        NOT NULL REFERENCES borrow_request_lines(id),
    equipment_id        UUID        NOT NULL REFERENCES equipment(id),
    management_type     VARCHAR(15) NOT NULL CHECK (management_type IN ('BY_SERIAL', 'BY_QUANTITY')),
    transfer_quantity   INT,
    status              VARCHAR(15) NOT NULL DEFAULT 'PENDING'
                            CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED')),
    reject_reason       TEXT,
    borrower_note       TEXT,
    decided_at          TIMESTAMPTZ,
    decided_by          UUID        REFERENCES users(id),
    created_by          UUID        REFERENCES users(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS asset_handover_skus (
    id              UUID NOT NULL DEFAULT gen_random_uuid(),
    handover_id     UUID NOT NULL REFERENCES asset_handover_requests(id) ON DELETE CASCADE,
    sku_id          UUID NOT NULL REFERENCES equipment_skus(id),
    sku_code        VARCHAR(50) NOT NULL,
    PRIMARY KEY (id)
);

CREATE INDEX IF NOT EXISTS idx_handover_from_borrow
    ON asset_handover_requests(from_borrow_id);
CREATE INDEX IF NOT EXISTS idx_handover_to_borrow
    ON asset_handover_requests(to_borrow_id);
CREATE INDEX IF NOT EXISTS idx_handover_equipment
    ON asset_handover_requests(equipment_id);
CREATE INDEX IF NOT EXISTS idx_handover_status
    ON asset_handover_requests(status);
CREATE INDEX IF NOT EXISTS idx_handover_skus_handover
    ON asset_handover_skus(handover_id);
CREATE INDEX IF NOT EXISTS idx_handover_skus_sku
    ON asset_handover_skus(sku_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_one_active_handover_per_equipment
    ON asset_handover_requests(from_borrow_id, equipment_id)
    WHERE status = 'PENDING';

ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'new_borrow',
    'approved',
    'rejected',
    'pending_verify',
    'returned',
    'NEW_BORROW_REQUEST',
    'BORROW_RETURNING',
    'BORROW_CANCELLED',
    'STALE_PENDING_REMINDER',
    'BORROW_APPROVED',
    'BORROW_REJECTED',
    'BORROW_HANDOVER',
    'BORROW_NOT_COLLECTED',
    'RETURN_CONFIRMED',
    'PICKUP_REMINDER',
    'BORROW_EXTENSION_APPROVED',
    'BORROW_EXTENSION_REJECTED',
    'EXTENSION_CONFLICT',
    'RETURN_DEADLINE_REMINDER',
    'BORROW_OVERDUE',
    'HANDOVER_REQUESTED',
    'HANDOVER_ACCEPTED',
    'HANDOVER_REJECTED'
));
