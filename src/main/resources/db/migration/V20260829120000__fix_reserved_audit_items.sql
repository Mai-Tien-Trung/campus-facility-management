-- RESERVED means the SKU is allocated to a borrow request but has not left the warehouse.
-- Reclassify only open audit snapshots created by the old logic. Completed/cancelled
-- sessions remain untouched so their historical result is immutable.
UPDATE audit_session_items AS item
SET is_auto_confirmed = FALSE,
    is_found = NULL
FROM audit_sessions AS session,
     equipment_skus AS sku
WHERE item.session_id = session.id
  AND item.sku_id = sku.id
  AND session.status = 'IN_PROGRESS'
  AND sku.status = 'RESERVED'
  AND item.is_auto_confirmed = TRUE;

COMMENT ON COLUMN audit_session_items.is_auto_confirmed
    IS 'TRUE only when the SKU was BORROWED (already outside the warehouse) when the audit session was created';
