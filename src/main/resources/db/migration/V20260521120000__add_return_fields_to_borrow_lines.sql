-- Lưu thông tin user trả thiết bị: ảnh chứng minh, ghi chú và tình trạng thiết bị.
-- Áp dụng cho cả BY_SERIAL và BY_QUANTITY.
-- return_condition dùng cho BY_QUANTITY; BY_SERIAL lưu condition trên bảng borrow_items.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS return_image_url TEXT,
    ADD COLUMN IF NOT EXISTS return_note      TEXT,
    ADD COLUMN IF NOT EXISTS return_condition VARCHAR(15);
