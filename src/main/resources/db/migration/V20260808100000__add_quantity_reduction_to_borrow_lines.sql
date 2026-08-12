-- Tracks the quantity before auto-cut so the note can explain what changed.
-- Both columns are NULL until warehouse handover applies an auto-cut.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS original_requested_quantity INT          NULL,
    ADD COLUMN IF NOT EXISTS quantity_reduction_note     TEXT         NULL;
