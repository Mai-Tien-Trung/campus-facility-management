-- Serials admin excluded during pre-approve deduct; FIFO on confirm skips these IDs.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS excluded_sku_ids jsonb;
