-- Admin note when rejecting a specific equipment line in a borrow request.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS disapprove_note TEXT;
