-- V20260811123000__repair_ticket_items_support_by_quantity.sql
-- Allow BY_QUANTITY lines on repair tickets (no SKU; quantity >= 1).

ALTER TABLE repair_ticket_items
    ALTER COLUMN sku_id DROP NOT NULL,
    ALTER COLUMN sku_code DROP NOT NULL;

ALTER TABLE repair_ticket_items
    ADD COLUMN IF NOT EXISTS management_type VARCHAR(15) NOT NULL DEFAULT 'BY_SERIAL',
    ADD COLUMN IF NOT EXISTS quantity INT NOT NULL DEFAULT 1;

ALTER TABLE repair_ticket_items
    DROP CONSTRAINT IF EXISTS chk_rti_management_type,
    DROP CONSTRAINT IF EXISTS chk_rti_line_shape;

ALTER TABLE repair_ticket_items
    ADD CONSTRAINT chk_rti_management_type
        CHECK (management_type IN ('BY_SERIAL', 'BY_QUANTITY')),
    ADD CONSTRAINT chk_rti_line_shape
        CHECK (
            (management_type = 'BY_SERIAL'
                AND sku_id IS NOT NULL
                AND sku_code IS NOT NULL
                AND quantity = 1)
            OR
            (management_type = 'BY_QUANTITY'
                AND sku_id IS NULL
                AND sku_code IS NULL
                AND quantity >= 1)
        );

-- One BY_QUANTITY line per equipment within a ticket
CREATE UNIQUE INDEX IF NOT EXISTS uq_rti_ticket_qty_equipment
    ON repair_ticket_items (ticket_id, equipment_id)
    WHERE management_type = 'BY_QUANTITY';

COMMENT ON COLUMN repair_ticket_items.management_type IS 'BY_SERIAL = gắn SKU; BY_QUANTITY = gắn số lượng';
COMMENT ON COLUMN repair_ticket_items.quantity IS 'Luôn 1 với BY_SERIAL; số lượng hỏng với BY_QUANTITY';
