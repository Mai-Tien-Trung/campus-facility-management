-- Phase 4: BY_QUANTITY repair — track units pending liquidation separately from available stock.

ALTER TABLE equipment
    ADD COLUMN IF NOT EXISTS for_sale_quantity INT NOT NULL DEFAULT 0;

ALTER TABLE equipment
    DROP CONSTRAINT IF EXISTS equipment_for_sale_quantity_nonneg;

ALTER TABLE equipment
    ADD CONSTRAINT equipment_for_sale_quantity_nonneg
        CHECK (for_sale_quantity >= 0);

ALTER TABLE equipment
    DROP CONSTRAINT IF EXISTS equipment_qty_balance;

ALTER TABLE equipment
    ADD CONSTRAINT equipment_qty_balance
        CHECK (total_quantity >= available_quantity + for_sale_quantity);

COMMENT ON COLUMN equipment.for_sale_quantity
    IS 'BY_QUANTITY: đơn vị không sửa được, chờ bán/thanh lý (không tính vào available)';
