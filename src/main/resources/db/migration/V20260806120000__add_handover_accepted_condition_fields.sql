-- ============================================================
-- Add B's accepted-condition fields to handover tables.
-- These capture B's own inspection at the time of accepting,
-- separate from A's declared conditions (condition / good_quantity etc.)
-- ============================================================

-- Per-SKU accepted condition declared by B when accepting (BY_SERIAL)
ALTER TABLE asset_handover_skus
    ADD COLUMN IF NOT EXISTS accepted_condition VARCHAR(10) NULL;

-- Quantity breakdown accepted by B (BY_QUANTITY)
ALTER TABLE asset_handover_requests
    ADD COLUMN IF NOT EXISTS accepted_good_quantity    INT NULL,
    ADD COLUMN IF NOT EXISTS accepted_damaged_quantity INT NULL,
    ADD COLUMN IF NOT EXISTS accepted_lost_quantity    INT NULL;
