-- ============================================================
-- V20260510223900: Create Audit Session Tables
-- - audit_sessions      : Phiếu kiểm kê định kỳ (header)
-- - audit_session_items : Chi tiết từng item trong phiếu (pre-populated)
-- ============================================================

-- ── 1. AUDIT SESSIONS ────────────────────────────────────────
-- Mỗi row là 1 phiếu kiểm kê do Admin tạo.
-- Phiếu bắt đầu ở IN_PROGRESS, kết thúc ở COMPLETED (bất biến).
CREATE TABLE audit_sessions (
    id           UUID        NOT NULL DEFAULT uuid_generate_v4(),
    name         VARCHAR(255) NOT NULL,
    notes        TEXT,

    -- AuditScope enum: ALL | BY_SERIAL | BY_QUANTITY
    scope        VARCHAR(20) NOT NULL
                     CHECK (scope IN ('ALL', 'BY_SERIAL', 'BY_QUANTITY')),

    -- AuditSessionStatus enum: IN_PROGRESS | COMPLETED
    status       VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS'
                     CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),

    created_by   UUID        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at TIMESTAMPTZ,

    PRIMARY KEY (id),
    CONSTRAINT fk_audit_session_created_by
        FOREIGN KEY (created_by) REFERENCES users(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
);

COMMENT ON TABLE  audit_sessions              IS 'Phiếu kiểm kê định kỳ — Admin tạo để kiểm nhiều thiết bị trong 1 lần';
COMMENT ON COLUMN audit_sessions.scope        IS 'Phạm vi: ALL=toàn bộ, BY_SERIAL=theo serial, BY_QUANTITY=theo số lượng';
COMMENT ON COLUMN audit_sessions.status       IS 'IN_PROGRESS: đang kiểm; COMPLETED: đã đóng phiếu, kho đã cập nhật';
COMMENT ON COLUMN audit_sessions.completed_at IS 'Thời điểm Admin bấm hoàn thành — NULL khi còn IN_PROGRESS';

-- ── 2. AUDIT SESSION ITEMS ────────────────────────────────────
-- Mỗi row là 1 đơn vị cần kiểm trong phiếu.
-- BY_SERIAL  → 1 row / SKU  (sku_id NOT NULL, counted_quantity NULL)
-- BY_QUANTITY → 1 row / thiết bị (sku_id NULL, counted_quantity nullable)
CREATE TABLE audit_session_items (
    id                 UUID NOT NULL DEFAULT uuid_generate_v4(),
    session_id         UUID NOT NULL,
    equipment_id       UUID NOT NULL,

    -- ── BY_SERIAL fields ──────────────────────────────────────
    -- NULL khi item này thuộc thiết bị BY_QUANTITY
    sku_id             UUID,
    -- Cache mã SKU để tránh JOIN khi Admin quét barcode
    sku_code           VARCHAR(50),
    -- NULL = chưa xử lý | TRUE = tìm thấy | FALSE = không tìm thấy (mất)
    is_found           BOOLEAN,
    -- TRUE nếu SKU có status BORROWED/RESERVED → hệ thống tự tick, không cần quét
    is_auto_confirmed  BOOLEAN NOT NULL DEFAULT FALSE,

    -- ── BY_QUANTITY fields ────────────────────────────────────
    -- Cache total_quantity của thiết bị tại thời điểm tạo phiếu
    system_quantity    INT,
    -- Số Admin đếm thực tế; NULL = chưa nhập / chọn bỏ qua (NULL = giữ nguyên khi complete)
    counted_quantity   INT,

    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_asi_session
        FOREIGN KEY (session_id) REFERENCES audit_sessions(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_asi_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_asi_sku
        FOREIGN KEY (sku_id) REFERENCES equipment_skus(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
);

-- Index tìm kiếm nhanh theo session
CREATE INDEX idx_asi_session    ON audit_session_items(session_id);
CREATE INDEX idx_asi_equipment  ON audit_session_items(equipment_id);

-- Đảm bảo mỗi SKU chỉ xuất hiện 1 lần trong 1 phiếu
CREATE UNIQUE INDEX idx_asi_session_sku
    ON audit_session_items(session_id, sku_id)
    WHERE sku_id IS NOT NULL;

-- Index tìm kiếm nhanh khi Admin quét barcode
CREATE INDEX idx_asi_sku_code ON audit_session_items(session_id, sku_code)
    WHERE sku_code IS NOT NULL;

-- Trigger tự cập nhật updated_at
CREATE TRIGGER set_updated_at_audit_session_items
    BEFORE UPDATE ON audit_session_items
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE  audit_session_items                    IS 'Chi tiết từng item cần kiểm trong phiếu — pre-populated khi tạo phiếu';
COMMENT ON COLUMN audit_session_items.sku_id             IS 'NOT NULL với BY_SERIAL item; NULL với BY_QUANTITY item';
COMMENT ON COLUMN audit_session_items.sku_code           IS 'Cache mã barcode SKU để lookup nhanh khi quét';
COMMENT ON COLUMN audit_session_items.is_found           IS 'NULL=chưa xử lý | TRUE=tìm thấy | FALSE=mất';
COMMENT ON COLUMN audit_session_items.is_auto_confirmed  IS 'TRUE nếu SKU đang BORROWED/RESERVED — hệ thống tự xác nhận, không cần Admin quét';
COMMENT ON COLUMN audit_session_items.system_quantity    IS 'total_quantity của thiết bị tại thời điểm tạo phiếu (snapshot)';
COMMENT ON COLUMN audit_session_items.counted_quantity   IS 'Số Admin đếm thực tế; NULL = bỏ qua (giữ nguyên số lượng hệ thống khi complete)';
