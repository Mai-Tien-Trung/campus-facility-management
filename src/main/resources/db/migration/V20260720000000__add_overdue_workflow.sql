-- ============================================================
-- V20260720000000: Add OVERDUE borrow status + asset handover requests
-- ============================================================

-- 1. Extend borrow_requests status check to include OVERDUE and DRAFT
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

-- 2. Add overdue_at timestamp for audit
ALTER TABLE borrow_requests
    ADD COLUMN IF NOT EXISTS overdue_at TIMESTAMPTZ;

-- 3. Create asset_handover_requests table
CREATE TABLE asset_handover_requests (
    id                  UUID        NOT NULL DEFAULT gen_random_uuid(),
    from_borrow_id      UUID        NOT NULL REFERENCES borrow_requests(id),
    to_borrow_id        UUID        NOT NULL REFERENCES borrow_requests(id),
    from_detail_id      UUID        NOT NULL REFERENCES borrow_request_lines(id),
    to_detail_id        UUID        NOT NULL REFERENCES borrow_request_lines(id),
    equipment_id        UUID        NOT NULL REFERENCES equipment(id),
    management_type     VARCHAR(15) NOT NULL CHECK (management_type IN ('BY_SERIAL', 'BY_QUANTITY')),

    -- BY_QUANTITY: number of units to transfer
    transfer_quantity   INT,

    status              VARCHAR(15) NOT NULL DEFAULT 'PENDING'
                            CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED')),

    reject_reason       TEXT,
    borrower_note       TEXT,       -- note from borrower A when creating
    decided_at          TIMESTAMPTZ,
    decided_by          UUID        REFERENCES users(id),  -- borrower B who accepts/rejects

    created_by          UUID        REFERENCES users(id),  -- borrower A or admin on behalf
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id)
);

-- SKU-specific: which serials are being transferred
CREATE TABLE asset_handover_skus (
    id              UUID NOT NULL DEFAULT gen_random_uuid(),
    handover_id     UUID NOT NULL REFERENCES asset_handover_requests(id) ON DELETE CASCADE,
    sku_id          UUID NOT NULL REFERENCES equipment_skus(id),
    sku_code        VARCHAR(50) NOT NULL,
    PRIMARY KEY (id)
);

CREATE INDEX idx_handover_from_borrow ON asset_handover_requests(from_borrow_id);
CREATE INDEX idx_handover_to_borrow   ON asset_handover_requests(to_borrow_id);
CREATE INDEX idx_handover_equipment   ON asset_handover_requests(equipment_id);
CREATE INDEX idx_handover_status      ON asset_handover_requests(status);
CREATE INDEX idx_handover_skus_handover ON asset_handover_skus(handover_id);
CREATE INDEX idx_handover_skus_sku      ON asset_handover_skus(sku_id);

-- One PENDING handover per overdue request per equipment at a time
CREATE UNIQUE INDEX uq_one_active_handover_per_equipment
    ON asset_handover_requests(from_borrow_id, equipment_id)
    WHERE status = 'PENDING';

-- 4. Extend notifications type check to include OVERDUE + HANDOVER types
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
