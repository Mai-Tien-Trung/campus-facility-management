-- V20260613000000__add_warranty_fields_to_equipment_skus.sql
-- Thêm 2 cột bảo hành vào bảng equipment_skus.
-- Cả 2 cột đều nullable — SKU cũ không bị ảnh hưởng.

ALTER TABLE equipment_skus
    ADD COLUMN warranty_expires_at  TIMESTAMPTZ,
    ADD COLUMN warranty_doc_url     TEXT;

COMMENT ON COLUMN equipment_skus.warranty_expires_at IS 'Ngày hết hạn bảo hành của từng cá thể SKU (mỗi đợt mua có thể khác nhau)';
COMMENT ON COLUMN equipment_skus.warranty_doc_url    IS 'URL file PDF giấy bảo hành trên Cloudinary (folder: warranty-docs/)';
