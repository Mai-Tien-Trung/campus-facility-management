-- Thêm trạng thái DRAFT: đơn mượn vừa tạo, user có 30 phút để chỉnh sửa/hủy.
-- DRAFT không hiển thị với admin; scheduler tự động chuyển sang PENDING sau 30 phút.

ALTER TABLE borrow_requests
    DROP CONSTRAINT IF EXISTS borrow_requests_status_check;

ALTER TABLE borrow_requests
    ADD CONSTRAINT borrow_requests_status_check
        CHECK (status IN (
            'DRAFT',
            'PENDING',
            'APPROVED',
            'REJECTED',
            'BORROWED',
            'NOT_COLLECTED',
            'RETURNING',
            'RETURNED',
            'CANCELLED'
        ));

COMMENT ON COLUMN borrow_requests.status IS
    'DRAFT | PENDING | APPROVED | REJECTED | BORROWED | NOT_COLLECTED | RETURNING | RETURNED | CANCELLED';
