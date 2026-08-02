-- Đánh dấu từng dòng đã bàn giao (kho hoặc A→B).
-- Đơn APPROVED chỉ chuyển BORROWED khi mọi dòng confirmed đều đã handover_confirmed_by_admin = true.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS handover_confirmed_by_admin BOOLEAN NOT NULL DEFAULT FALSE;
