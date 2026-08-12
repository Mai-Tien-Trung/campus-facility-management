-- Reconcile available_quantity for BY_SERIAL equipment.
--
-- Design rule: totalQuantity is fixed (admin-set) and never auto-changed by code.
--              availableQuantity tracks usable-in-warehouse units and decreases
--              permanently when DAMAGED/LOST units are confirmed.
--
-- For BY_SERIAL, available_quantity should equal the count of SKUs with
-- status = 'AVAILABLE' (physically in the warehouse, ready to lend out).
-- RESERVED/BORROWED/DAMAGED/LOST/MAINTENANCE SKUs are not "available".
--
-- This migration corrects any drift that accumulated before this rule was enforced.
-- BY_QUANTITY equipment is excluded: its available_quantity is managed by the
-- borrow/return workflow and may legitimately differ from a simple SKU count.

UPDATE equipment e
SET available_quantity = (
    SELECT COUNT(*)
    FROM equipment_skus s
    WHERE s.equipment_id = e.id
      AND s.status = 'AVAILABLE'
)
WHERE e.management_type = 'BY_SERIAL'
  AND e.deleted_at IS NULL;
