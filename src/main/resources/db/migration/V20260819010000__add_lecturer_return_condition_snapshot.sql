-- Snapshot tình trạng người mượn báo cáo khi trả, để giữ song song với tình trạng admin xác nhận.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS lecturer_quantity_breakdown JSONB;

COMMENT ON COLUMN borrow_request_lines.lecturer_quantity_breakdown IS
    'Phân bổ tình trạng người mượn báo cáo (BY_QUANTITY). JSON array: [{condition, quantity}].';

ALTER TABLE borrow_items
    ADD COLUMN IF NOT EXISTS lecturer_return_condition VARCHAR(15);

ALTER TABLE borrow_items
    DROP CONSTRAINT IF EXISTS borrow_items_lecturer_return_condition_check;

ALTER TABLE borrow_items
    ADD CONSTRAINT borrow_items_lecturer_return_condition_check
    CHECK (lecturer_return_condition IS NULL OR lecturer_return_condition IN ('GOOD', 'DAMAGED', 'LOST'));

COMMENT ON COLUMN borrow_items.lecturer_return_condition IS
    'Tình trạng người mượn báo cáo khi trả SKU (BY_SERIAL). return_condition là giá trị admin xác nhận.';
