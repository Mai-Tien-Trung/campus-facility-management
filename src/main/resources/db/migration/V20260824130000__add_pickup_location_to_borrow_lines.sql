-- Nơi giáo viên đến lấy thiết bị — text hiển thị trên dòng đơn, không ảnh hưởng inventory.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS pickup_location VARCHAR(200);

COMMENT ON COLUMN borrow_request_lines.pickup_location IS
    'Nơi lấy thiết bị (set lúc admin duyệt dòng). Chỉ thông tin hiển thị, không liên quan tồn kho.';
