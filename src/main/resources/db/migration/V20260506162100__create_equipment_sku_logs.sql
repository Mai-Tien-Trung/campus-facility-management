-- ============================================================
-- V20260506162100: Create equipment_sku_logs table
--
-- Mục đích: Lưu lịch sử chuyển trạng thái của từng mã SKU (BY_SERIAL).
-- Append-only log — không bao giờ UPDATE hay DELETE.
--
-- Cột source phân biệt nguồn gốc thay đổi:
--   STOCK_IMPORT         — Admin nhập kho, SKU vừa tạo
--   ADMIN_STATUS_UPDATE  — Admin gọi API #20 đổi trạng thái trực tiếp
--   AUDIT_LOST           — Kiểm kê phát hiện mất (AVAILABLE → LOST)
--   BORROW_LOCK          — User tạo đơn mượn (AVAILABLE → RESERVED)
--   BORROW_APPROVE       — Admin duyệt đơn (RESERVED → BORROWED)
--   BORROW_RETURN        — User trả nguyên vẹn (BORROWED → AVAILABLE)
--   BORROW_DAMAGED       — User trả bị hỏng (BORROWED → DAMAGED)
--   BORROW_CANCEL        — Đơn bị hủy/từ chối (RESERVED → AVAILABLE)
--
-- borrowerName KHÔNG lưu tại đây — lấy qua JOIN borrow_items → borrow_requests → users
-- ============================================================

CREATE TABLE equipment_sku_logs (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    sku_id      UUID         NOT NULL
                                 REFERENCES equipment_skus(id) ON DELETE CASCADE,
    from_status VARCHAR(15),                        -- NULL khi mới nhập kho lần đầu
    to_status   VARCHAR(15)  NOT NULL,
    changed_by  UUID         REFERENCES users(id) ON DELETE SET NULL,
    source      VARCHAR(30)  NOT NULL,
    notes       TEXT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Index cho query lịch sử theo SKU (API #25)
CREATE INDEX idx_sku_logs_sku_id
    ON equipment_sku_logs(sku_id);

-- Index cho query lịch sử theo thời gian (ORDER BY created_at DESC)
CREATE INDEX idx_sku_logs_created_at
    ON equipment_sku_logs(created_at DESC);

-- Comments
COMMENT ON TABLE equipment_sku_logs
    IS 'Append-only audit log — lịch sử chuyển trạng thái từng mã SKU (BY_SERIAL)';

COMMENT ON COLUMN equipment_sku_logs.from_status
    IS 'Trạng thái trước khi thay đổi. NULL = SKU mới được tạo lần đầu (STOCK_IMPORT)';

COMMENT ON COLUMN equipment_sku_logs.changed_by
    IS 'Admin thực hiện hành động. NULL với BORROW_* (hệ thống tự động)';

COMMENT ON COLUMN equipment_sku_logs.source
    IS 'Nguồn gốc thay đổi: STOCK_IMPORT | ADMIN_STATUS_UPDATE | AUDIT_LOST | BORROW_LOCK | BORROW_APPROVE | BORROW_RETURN | BORROW_DAMAGED | BORROW_CANCEL';
