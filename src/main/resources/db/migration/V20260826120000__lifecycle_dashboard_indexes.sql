-- Indexes for admin lifecycle dashboard aggregations (borrow / repair / sale).

CREATE INDEX IF NOT EXISTS idx_borrow_requests_lifecycle
    ON borrow_requests (borrow_date, status)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_borrow_request_lines_lifecycle_equipment
    ON borrow_request_lines (equipment_id)
    WHERE deleted_at IS NULL;

CREATE INDEX IF NOT EXISTS idx_repair_ticket_items_resolved
    ON repair_ticket_items (resolved_at, line_status);

CREATE INDEX IF NOT EXISTS idx_liquidation_records_sold_at
    ON liquidation_records (sold_at DESC);
