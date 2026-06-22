CREATE INDEX IF NOT EXISTS idx_import_batches_warranty_expires
    ON import_batches (warranty_expires_at);

CREATE INDEX IF NOT EXISTS idx_import_batches_equipment_warranty
    ON import_batches (equipment_id, warranty_expires_at);

CREATE INDEX IF NOT EXISTS idx_equipment_skus_batch_warranty
    ON equipment_skus (batch_id, warranty_expires_at);
