CREATE INDEX IF NOT EXISTS idx_equipment_skus_warranty_expires
    ON equipment_skus (warranty_expires_at);
