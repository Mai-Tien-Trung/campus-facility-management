-- Allow quantity = 0 on borrow_request_lines for warehouse auto-cut when
-- nothing can be fulfilled after replacement (business rule: cut-to-zero is valid).
ALTER TABLE borrow_request_lines
    DROP CONSTRAINT IF EXISTS borrow_request_lines_quantity_check;

ALTER TABLE borrow_request_lines
    ADD CONSTRAINT borrow_request_lines_quantity_check CHECK (quantity >= 0);
