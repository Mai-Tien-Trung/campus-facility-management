-- Admin xác nhận trả từng dòng thiết bị sau khi kiểm tra tình trạng.
-- Khi tất cả các dòng được confirmed → đơn chuyển sang RETURNED.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS return_confirmed_by_admin BOOLEAN NOT NULL DEFAULT FALSE;
