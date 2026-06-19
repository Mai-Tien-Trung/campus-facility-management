-- V20260620000000__warranty_refactor.sql
-- Warranty refactor theo yêu cầu khách hàng (18/06/2026):
--   1. Xóa warranty_doc_url (không còn lưu PDF bảo hành)
--   2. Thêm warranty_started_at vào equipment_skus (ngày bắt đầu BH)
--   3. Thêm warranty_started_at + contract_number vào import_batches

-- ── equipment_skus ──────────────────────────────────────────────────────────
ALTER TABLE equipment_skus
    DROP COLUMN IF EXISTS warranty_doc_url,
    ADD COLUMN warranty_started_at TIMESTAMPTZ;

COMMENT ON COLUMN equipment_skus.warranty_started_at IS 'Ngày bắt đầu bảo hành (ngày mua) — mặc định = ngày tạo lô, Admin sửa được';

-- ── import_batches ──────────────────────────────────────────────────────────
ALTER TABLE import_batches
    ADD COLUMN warranty_started_at TIMESTAMPTZ,
    ADD COLUMN contract_number     VARCHAR(100);

COMMENT ON COLUMN import_batches.warranty_started_at IS 'Ngày bắt đầu bảo hành của lô — mặc định = ngày nhập kho';
COMMENT ON COLUMN import_batches.contract_number     IS 'Số hợp đồng mua bán — thay thế PDF bảo hành';
