-- ============================================================
-- V13: Enhance Equipment & Equipment SKUs
-- - Add 'reserved' and 'lost' to equipment_skus.status CHECK
-- - Add updated_by (audit trail) to equipment_skus
-- - Add deleted_at (soft delete) to equipment
-- - Tighten available_quantity CHECK: also enforce <= total_quantity
-- ============================================================

-- ── 1. EQUIPMENT_SKUS: Extend status CHECK ───────────────────
-- PostgreSQL requires DROP + ADD to modify a CHECK constraint

ALTER TABLE equipment_skus
    DROP CONSTRAINT IF EXISTS equipment_skus_status_check;

ALTER TABLE equipment_skus
    ADD CONSTRAINT equipment_skus_status_check
        CHECK (status IN (
            'available',    -- Trong kho, sẵn sàng cho mượn
            'reserved',     -- Đã lock-in, chờ Admin duyệt đơn mượn
            'borrowed',     -- Đang được mượn
            'maintenance',  -- Đang sửa chữa
            'damaged',      -- Hỏng hẳn, không dùng được
            'lost'          -- Đã mất
        ));

-- ── 2. EQUIPMENT_SKUS: Add updated_by (audit trail) ─────────
ALTER TABLE equipment_skus
    ADD COLUMN IF NOT EXISTS updated_by UUID;

ALTER TABLE equipment_skus
    ADD CONSTRAINT fk_sku_updated_by
        FOREIGN KEY (updated_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE;

COMMENT ON COLUMN equipment_skus.updated_by IS 'Admin who last changed this SKU status';
COMMENT ON COLUMN equipment_skus.status      IS 'available/reserved/borrowed/maintenance/damaged/lost';

-- ── 3. EQUIPMENT: Add deleted_at for soft delete ─────────────
ALTER TABLE equipment
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

COMMENT ON COLUMN equipment.deleted_at IS 'NULL = active; non-NULL = soft deleted. All queries must filter WHERE deleted_at IS NULL';

-- ── 4. EQUIPMENT: Tighten available_quantity CHECK ───────────
-- Old constraint only enforced >= 0 for both columns
-- New constraint also enforces available_quantity <= total_quantity

ALTER TABLE equipment
    DROP CONSTRAINT IF EXISTS chk_equipment_qty;

ALTER TABLE equipment
    ADD CONSTRAINT chk_equipment_qty
        CHECK (
            available_quantity >= 0
            AND total_quantity >= 0
            AND available_quantity <= total_quantity
        );

COMMENT ON CONSTRAINT chk_equipment_qty ON equipment
    IS 'Ensures available stock is always non-negative and never exceeds total stock';
