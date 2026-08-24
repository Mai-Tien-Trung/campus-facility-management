-- Phase 3: repair line results, CLOSED tickets, FOR_SALE SKU status.

-- ── repair_ticket_items: line result fields ──
ALTER TABLE repair_ticket_items
    ADD COLUMN IF NOT EXISTS line_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS repair_note TEXT,
    ADD COLUMN IF NOT EXISTS resolved_by UUID,
    ADD COLUMN IF NOT EXISTS resolved_at TIMESTAMPTZ;

ALTER TABLE repair_ticket_items
    DROP CONSTRAINT IF EXISTS repair_ticket_items_line_status_check;

ALTER TABLE repair_ticket_items
    ADD CONSTRAINT repair_ticket_items_line_status_check
        CHECK (line_status IN ('PENDING', 'IN_REPAIR', 'REPAIRED', 'UNREPAIRABLE'));

ALTER TABLE repair_ticket_items
    DROP CONSTRAINT IF EXISTS fk_rti_resolved_by;

ALTER TABLE repair_ticket_items
    ADD CONSTRAINT fk_rti_resolved_by
        FOREIGN KEY (resolved_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE;

COMMENT ON COLUMN repair_ticket_items.line_status IS 'PENDING → IN_REPAIR (start) → REPAIRED | UNREPAIRABLE';

-- ── repair_tickets: CLOSED + closed_at ──
ALTER TABLE repair_tickets
    ADD COLUMN IF NOT EXISTS closed_at TIMESTAMPTZ;

ALTER TABLE repair_tickets
    DROP CONSTRAINT IF EXISTS repair_tickets_status_check;

ALTER TABLE repair_tickets
    ADD CONSTRAINT repair_tickets_status_check
        CHECK (status IN ('OPEN', 'IN_REPAIR', 'CLOSED'));

COMMENT ON COLUMN repair_tickets.status IS 'OPEN | IN_REPAIR | CLOSED';
COMMENT ON COLUMN repair_tickets.closed_at IS 'Thời điểm tất cả dòng đã có kết quả';

-- ── equipment_skus: FOR_SALE (liquidation pending) ──
ALTER TABLE equipment_skus
    DROP CONSTRAINT IF EXISTS equipment_skus_status_check;

ALTER TABLE equipment_skus
    ADD CONSTRAINT equipment_skus_status_check
        CHECK (status IN (
            'AVAILABLE',
            'RESERVED',
            'BORROWED',
            'MAINTENANCE',
            'DAMAGED',
            'LOST',
            'DISPOSED',
            'FOR_SALE'
        ));

COMMENT ON COLUMN equipment_skus.status
    IS 'AVAILABLE/RESERVED/BORROWED/MAINTENANCE/DAMAGED/LOST/DISPOSED/FOR_SALE';
