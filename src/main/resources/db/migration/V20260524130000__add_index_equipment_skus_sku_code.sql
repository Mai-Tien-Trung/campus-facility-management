-- V20260524130000__add_index_equipment_skus_sku_code.sql
-- Thêm index trên cột sku_code trong bảng equipment_skus.
-- Mục đích: tối ưu tra cứu SKU theo mã quét QR (GET /equipments/items/lookup?code=).
-- IF NOT EXISTS đảm bảo idempotent nếu index đã tồn tại từ trước.

CREATE INDEX IF NOT EXISTS idx_equipment_skus_sku_code
    ON equipment_skus (sku_code);
