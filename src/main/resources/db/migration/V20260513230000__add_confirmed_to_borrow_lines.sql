-- Cho phép admin xác nhận từng dòng thiết bị trong đơn mượn.
-- Khi tất cả dòng đều confirmed_by_admin = true → đơn được chuyển sang APPROVED.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS confirmed_by_admin BOOLEAN NOT NULL DEFAULT FALSE;
