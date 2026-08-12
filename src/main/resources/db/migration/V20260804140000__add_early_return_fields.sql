-- Early return: track remaining held quantity and per-SKU return progress.
-- Allows partial return of BY_SERIAL SKUs and BY_QUANTITY amounts within a borrow.

ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS outstanding_quantity INT,
    ADD COLUMN IF NOT EXISTS return_submitted_at TIMESTAMPTZ;

UPDATE borrow_request_lines
SET outstanding_quantity = CASE
    WHEN return_confirmed_by_admin THEN 0
    ELSE quantity
END
WHERE outstanding_quantity IS NULL;

-- Also repair rows accidentally left at 0 (column DEFAULT) while still active
UPDATE borrow_request_lines
SET outstanding_quantity = quantity
WHERE outstanding_quantity = 0
  AND COALESCE(return_confirmed_by_admin, false) = false
  AND quantity > 0;

ALTER TABLE borrow_request_lines
    ALTER COLUMN outstanding_quantity SET NOT NULL,
    ALTER COLUMN outstanding_quantity SET DEFAULT 0;

COMMENT ON COLUMN borrow_request_lines.outstanding_quantity IS
    'Units still held by borrower. Decreases on admin confirm of early/full return.';
COMMENT ON COLUMN borrow_request_lines.return_submitted_at IS
    'Set when user submits a (possibly partial) return batch for this line; cleared after admin confirm.';

ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS return_submitted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS return_confirmed_by_admin BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE borrow_items bi
SET return_confirmed_by_admin = TRUE
FROM borrow_request_lines brl
WHERE bi.borrow_request_detail_id = brl.id
  AND brl.return_confirmed_by_admin = TRUE
  AND bi.return_confirmed_by_admin = FALSE;

COMMENT ON COLUMN borrow_items.return_submitted_at IS
    'User included this SKU in a return batch awaiting admin confirm.';
COMMENT ON COLUMN borrow_items.return_confirmed_by_admin IS
    'Admin confirmed return of this SKU; inventory released.';

-- Allow multiple breakdown rows per condition (pending batch + history).
ALTER TABLE borrow_return_quantity_breakdown
    DROP CONSTRAINT IF EXISTS uq_breakdown_line_condition;

ALTER TABLE borrow_return_quantity_breakdown
    ADD COLUMN IF NOT EXISTS is_pending BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN borrow_return_quantity_breakdown.is_pending IS
    'TRUE = current early-return batch awaiting admin; FALSE = confirmed history.';
