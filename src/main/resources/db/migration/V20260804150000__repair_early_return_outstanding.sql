-- Repair early-return outstanding_quantity left at 0 (DEFAULT) on active lines.
UPDATE borrow_request_lines
SET outstanding_quantity = quantity
WHERE outstanding_quantity = 0
  AND COALESCE(return_confirmed_by_admin, false) = false
  AND quantity > 0
  AND deleted_at IS NULL;

-- If a return batch is waiting but breakdown rows lost is_pending, mark latest batch pending
-- when line has return_submitted_at and all breakdown rows are non-pending with no history intent.
UPDATE borrow_return_quantity_breakdown b
SET is_pending = true
FROM borrow_request_lines d
WHERE b.borrow_request_line_id = d.id
  AND d.return_submitted_at IS NOT NULL
  AND COALESCE(d.return_confirmed_by_admin, false) = false
  AND COALESCE(b.is_pending, false) = false
  AND NOT EXISTS (
      SELECT 1 FROM borrow_return_quantity_breakdown b2
      WHERE b2.borrow_request_line_id = d.id
        AND b2.is_pending = true
  );
