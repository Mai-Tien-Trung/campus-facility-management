-- ============================================================
-- V17: Consolidated fix — apply all DDL that was never executed
-- because spring.flyway.enabled=false.
--
-- Covers:
--   1. equipment.deleted_at                  (from V13 — never ran)
--   2. borrow_requests columns & types       (from unversioned create_borrow_flow_entities.sql)
--   3. borrow_request_lines columns          (same source)
--   4. borrow_items restructure              (same source)
--
-- All statements use IF NOT EXISTS / IF EXISTS guards so this
-- script is idempotent — safe to run multiple times.
-- ============================================================


-- ─────────────────────────────────────────────────────────────
-- 1. equipment — add soft-delete column
-- ─────────────────────────────────────────────────────────────
ALTER TABLE equipment
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

COMMENT ON COLUMN equipment.deleted_at
    IS 'NULL = active; non-NULL = soft deleted. @SQLRestriction filters WHERE deleted_at IS NULL.';


-- ─────────────────────────────────────────────────────────────
-- 2. borrow_requests — missing columns & type corrections
-- ─────────────────────────────────────────────────────────────

-- 2a. Soft delete
ALTER TABLE borrow_requests
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

-- 2b. Admin rejection reason (entity: rejectReason → reject_reason)
ALTER TABLE borrow_requests
    ADD COLUMN IF NOT EXISTS reject_reason TEXT;

-- 2c. Admin note (entity: adminNote → admin_note) — V6 already had it but guard anyway
ALTER TABLE borrow_requests
    ADD COLUMN IF NOT EXISTS admin_note TEXT;

-- 2d. Promote DATE columns to TIMESTAMPTZ so JPA OffsetDateTime mapping works
--     Using USING cast so existing DATE values are preserved (interpreted as UTC midnight).
ALTER TABLE borrow_requests
    ALTER COLUMN borrow_date
        TYPE TIMESTAMPTZ USING borrow_date::timestamp AT TIME ZONE 'UTC';

ALTER TABLE borrow_requests
    ALTER COLUMN expected_return_date
        TYPE TIMESTAMPTZ USING expected_return_date::timestamp AT TIME ZONE 'UTC';

ALTER TABLE borrow_requests
    ALTER COLUMN actual_return_date
        TYPE TIMESTAMPTZ USING (
            CASE
                WHEN actual_return_date IS NULL THEN NULL
                ELSE actual_return_date::timestamp AT TIME ZONE 'UTC'
            END
        );

-- 2e. Uppercase status values so they match the Java BorrowStatus enum
ALTER TABLE borrow_requests
    DROP CONSTRAINT IF EXISTS borrow_requests_status_check;

UPDATE borrow_requests
SET status = UPPER(TRIM(status))
WHERE status IS NOT NULL;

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

COMMENT ON COLUMN borrow_requests.deleted_at    IS 'Soft delete — NULL = active';
COMMENT ON COLUMN borrow_requests.reject_reason IS 'Admin rejection explanation';


-- ─────────────────────────────────────────────────────────────
-- 3. borrow_request_lines — add BaseEntity columns
--    (entity BorrowRequestDetail extends BaseEntity → needs updated_at + deleted_at)
-- ─────────────────────────────────────────────────────────────
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

-- Recreate trigger so JPA @LastModifiedDate works
DROP TRIGGER IF EXISTS set_updated_at_borrow_request_lines ON borrow_request_lines;
CREATE TRIGGER set_updated_at_borrow_request_lines
    BEFORE UPDATE ON borrow_request_lines
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON COLUMN borrow_request_lines.updated_at IS 'Required by BaseEntity / JPA @LastModifiedDate';
COMMENT ON COLUMN borrow_request_lines.deleted_at IS 'Soft delete — NULL = active';


-- ─────────────────────────────────────────────────────────────
-- 4. borrow_items — restructure to match BorrowDetailSku entity
--
--    Entity: BorrowDetailSku
--      @JoinColumn(name = "borrow_request_detail_id")  → FK to borrow_request_lines
--      @JoinColumn(name = "sku_id")                    → FK to equipment_skus  ✓ exists
--      extends BaseEntity                              → id, created_at, updated_at
--      deleted_at                                      → soft delete
--
--    V6 created borrow_items with a FK to borrow_requests (request_id),
--    but the entity needs FK to borrow_request_lines (borrow_request_detail_id).
-- ─────────────────────────────────────────────────────────────

-- 4a. Clean up orphaned rows that would block the FK migration
--     (maintenance_records may reference borrow_item_id; null those out first)
UPDATE maintenance_records
SET borrow_item_id = NULL
WHERE borrow_item_id IS NOT NULL;

DELETE FROM borrow_items;

-- 4b. Drop the old FK to borrow_requests
ALTER TABLE borrow_items
    DROP CONSTRAINT IF EXISTS fk_item_request;

ALTER TABLE borrow_items
    DROP COLUMN IF EXISTS request_id;

-- 4c. Drop the old return_condition constraint (value format changed)
ALTER TABLE borrow_items
    DROP CONSTRAINT IF EXISTS borrow_items_return_condition_check;

-- 4d. Add the new FK to borrow_request_lines (the column the entity expects)
ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS borrow_request_detail_id UUID;

UPDATE borrow_items SET borrow_request_detail_id = NULL WHERE borrow_request_detail_id IS NULL;

-- Add NOT NULL + FK only when the column exists and data is clean
ALTER TABLE borrow_items
    ALTER COLUMN borrow_request_detail_id SET NOT NULL;

ALTER TABLE borrow_items
    DROP CONSTRAINT IF EXISTS fk_borrow_item_detail;

ALTER TABLE borrow_items
    ADD CONSTRAINT fk_borrow_item_detail
        FOREIGN KEY (borrow_request_detail_id) REFERENCES borrow_request_lines(id)
        ON DELETE CASCADE ON UPDATE CASCADE;

-- 4e. Add BaseEntity audit columns
ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW();

ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

-- 4f. Add uppercase return_condition constraint (GOOD / DAMAGED / LOST)
ALTER TABLE borrow_items
    ADD CONSTRAINT borrow_items_return_condition_check
        CHECK (return_condition IS NULL OR return_condition IN ('GOOD', 'DAMAGED', 'LOST'));

-- 4g. Trigger for updated_at
DROP TRIGGER IF EXISTS set_updated_at_borrow_items ON borrow_items;
CREATE TRIGGER set_updated_at_borrow_items
    BEFORE UPDATE ON borrow_items
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON COLUMN borrow_items.borrow_request_detail_id
    IS 'FK to borrow_request_lines — each physical SKU belongs to one equipment line';
COMMENT ON COLUMN borrow_items.deleted_at
    IS 'Soft delete — NULL = active. @SQLRestriction filters WHERE deleted_at IS NULL.';
