-- Align borrow schema with Equipment Borrowing Flow entities:
-- soft delete, uppercase enums, TIMESTAMPTZ dates, line-level SKU assignment.

-- ── borrow_requests ──────────────────────────────────────────
ALTER TABLE borrow_requests
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

ALTER TABLE borrow_requests
    ADD COLUMN IF NOT EXISTS reject_reason TEXT;

ALTER TABLE borrow_requests
    DROP CONSTRAINT IF EXISTS borrow_requests_status_check;

UPDATE borrow_requests
SET status = UPPER(TRIM(status))
WHERE status IS NOT NULL;

-- Xử lý các rows có status không hợp lệ (không nằm trong whitelist)
-- có thể bị insert thủ công hoặc từ data cũ trước khi constraint được áp dụng
UPDATE borrow_requests
SET status = 'CANCELLED'
WHERE status NOT IN ('PENDING', 'APPROVED', 'REJECTED', 'BORROWED', 'RETURNING', 'RETURNED', 'CANCELLED');

ALTER TABLE borrow_requests
    ADD CONSTRAINT borrow_requests_status_check
        CHECK (status IN (
                          'PENDING',
                          'APPROVED',
                          'REJECTED',
                          'BORROWED',
                          'RETURNING',
                          'RETURNED',
                          'CANCELLED'
            ));

ALTER TABLE borrow_requests
    ALTER COLUMN status SET DEFAULT 'PENDING';

ALTER TABLE borrow_requests
    ALTER COLUMN borrow_date TYPE TIMESTAMPTZ USING borrow_date::timestamptz;

ALTER TABLE borrow_requests
    ALTER COLUMN expected_return_date TYPE TIMESTAMPTZ USING expected_return_date::timestamptz;

ALTER TABLE borrow_requests
    ALTER COLUMN actual_return_date TYPE TIMESTAMPTZ USING actual_return_date::timestamptz;

-- ── borrow_request_lines (detail rows extend BaseEntity) ─────
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

DROP TRIGGER IF EXISTS set_updated_at_borrow_request_lines ON borrow_request_lines;

CREATE TRIGGER set_updated_at_borrow_request_lines
    BEFORE UPDATE ON borrow_request_lines
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

-- ── borrow_items → physical SKU rows linked to a detail line ─
UPDATE maintenance_records
SET borrow_item_id = NULL
WHERE borrow_item_id IS NOT NULL;

DELETE FROM borrow_items;

ALTER TABLE borrow_items
    DROP CONSTRAINT IF EXISTS fk_item_request;

ALTER TABLE borrow_items
    DROP COLUMN IF EXISTS request_id;

ALTER TABLE borrow_items
    DROP CONSTRAINT IF EXISTS borrow_items_return_condition_check;

ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS borrow_request_detail_id UUID NOT NULL REFERENCES borrow_request_lines (id)
        ON DELETE CASCADE ON UPDATE CASCADE;

ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

ALTER TABLE borrow_items
    ADD CONSTRAINT borrow_items_return_condition_check
        CHECK (return_condition IS NULL OR return_condition IN ('GOOD', 'DAMAGED', 'LOST'));

DROP TRIGGER IF EXISTS set_updated_at_borrow_items ON borrow_items;

CREATE TRIGGER set_updated_at_borrow_items
    BEFORE UPDATE ON borrow_items
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON COLUMN borrow_requests.reject_reason IS 'Admin rejection explanation';
COMMENT ON COLUMN borrow_requests.deleted_at IS 'Soft delete — NULL = active';
COMMENT ON COLUMN borrow_items.borrow_request_detail_id IS 'FK to borrow_request_lines — SKU belongs to one equipment line';
COMMENT ON COLUMN borrow_request_lines.updated_at IS 'Required by BaseEntity / JPA auditing';
COMMENT ON COLUMN borrow_request_lines.deleted_at IS 'Soft delete — NULL = active';
