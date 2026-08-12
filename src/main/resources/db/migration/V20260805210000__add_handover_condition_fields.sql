-- ============================================================
-- Add condition fields to asset_handover_skus (BY_SERIAL)
-- Add quantity breakdown columns to asset_handover_requests (BY_QUANTITY)
-- ============================================================

-- Per-SKU condition declared by A at handover creation
ALTER TABLE asset_handover_skus
    ADD COLUMN IF NOT EXISTS condition VARCHAR(10) NULL;

-- Quantity breakdown summary on the handover request (BY_QUANTITY)
ALTER TABLE asset_handover_requests
    ADD COLUMN IF NOT EXISTS good_quantity    INT NULL,
    ADD COLUMN IF NOT EXISTS damaged_quantity INT NULL,
    ADD COLUMN IF NOT EXISTS lost_quantity    INT NULL;
