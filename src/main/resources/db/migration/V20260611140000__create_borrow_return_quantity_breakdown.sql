-- Lưu phân bổ số lượng theo tình trạng khi trả thiết bị BY_QUANTITY.
-- Mỗi row = 1 tình trạng (GOOD/DAMAGED/LOST) với số lượng tương ứng.
-- Tổng quantity trong nhóm = requestedQuantity của borrow_request_lines tương ứng.
CREATE TABLE borrow_return_quantity_breakdown (
    id                      UUID        NOT NULL DEFAULT uuid_generate_v4(),
    borrow_request_line_id  UUID        NOT NULL,
    condition               VARCHAR(15) NOT NULL CHECK (condition IN ('GOOD', 'DAMAGED', 'LOST')),
    quantity                INT         NOT NULL CHECK (quantity > 0),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),

    CONSTRAINT fk_qty_breakdown_line
        FOREIGN KEY (borrow_request_line_id)
        REFERENCES borrow_request_lines(id)
        ON DELETE CASCADE ON UPDATE CASCADE,

    CONSTRAINT uq_breakdown_line_condition
        UNIQUE (borrow_request_line_id, condition)
);

CREATE TRIGGER set_updated_at_borrow_return_quantity_breakdown
    BEFORE UPDATE ON borrow_return_quantity_breakdown
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();
