-- Admin can optionally deduct inventory before approving a normal (non-urgent) PENDING request.
ALTER TABLE borrow_request_lines
    ADD COLUMN IF NOT EXISTS inventory_deducted  BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS deducted_quantity   INTEGER NOT NULL DEFAULT 0;
