-- Add cancellable audit sessions and delayed disposal for damaged serial assets.

-- ── Audit sessions: IN_PROGRESS can now be cancelled without deleting history.
ALTER TABLE audit_sessions
    ADD COLUMN IF NOT EXISTS cancelled_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS cancelled_by UUID;

ALTER TABLE audit_sessions
    DROP CONSTRAINT IF EXISTS audit_sessions_status_check;

ALTER TABLE audit_sessions
    ADD CONSTRAINT audit_sessions_status_check
        CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED'));

ALTER TABLE audit_sessions
    DROP CONSTRAINT IF EXISTS fk_audit_session_cancelled_by;

ALTER TABLE audit_sessions
    ADD CONSTRAINT fk_audit_session_cancelled_by
        FOREIGN KEY (cancelled_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE;

COMMENT ON COLUMN audit_sessions.status
    IS 'IN_PROGRESS: đang kiểm; COMPLETED: đã đóng phiếu, kho đã cập nhật; CANCELLED: đã hủy, không cập nhật kho';
COMMENT ON COLUMN audit_sessions.cancelled_at
    IS 'Thời điểm Admin hủy phiếu kiểm kê đang IN_PROGRESS';
COMMENT ON COLUMN audit_sessions.cancelled_by
    IS 'Admin hủy phiếu kiểm kê; NULL nếu không resolve được user';

-- ── Equipment SKUs: keep damaged/disposed timestamps for automatic disposal.
ALTER TABLE equipment_skus
    ADD COLUMN IF NOT EXISTS damaged_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS disposed_at TIMESTAMPTZ;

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
            'DISPOSED'
        ));

UPDATE equipment_skus
SET damaged_at = COALESCE(updated_at, NOW())
WHERE status = 'DAMAGED'
  AND damaged_at IS NULL;

UPDATE equipment_skus
SET disposed_at = COALESCE(disposed_at, updated_at, NOW())
WHERE status = 'DISPOSED'
  AND disposed_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_equipment_skus_damaged_disposal
    ON equipment_skus(status, damaged_at)
    WHERE status = 'DAMAGED' AND damaged_at IS NOT NULL;

COMMENT ON COLUMN equipment_skus.status
    IS 'AVAILABLE/RESERVED/BORROWED/MAINTENANCE/DAMAGED/LOST/DISPOSED';
COMMENT ON COLUMN equipment_skus.damaged_at
    IS 'Thời điểm SKU bắt đầu được ghi nhận DAMAGED; dùng để auto-dispose sau ngưỡng cấu hình';
COMMENT ON COLUMN equipment_skus.disposed_at
    IS 'Thời điểm SKU được loại khỏi tài sản hoạt động; record vẫn giữ để truy vết';

COMMENT ON COLUMN equipment_sku_logs.source
    IS 'Nguồn gốc thay đổi: STOCK_IMPORT | ADMIN_STATUS_UPDATE | AUDIT_LOST | BORROW_LOCK | BORROW_APPROVE | BORROW_RETURN | BORROW_DAMAGED | BORROW_CANCEL | ASSET_HANDOVER | AUTO_DISPOSED';
