-- Tracks every time an SKU goes into damaged/maintenance state
-- Linked back to the borrow item that caused the damage
CREATE TABLE maintenance_records (
    id             UUID        NOT NULL DEFAULT uuid_generate_v4(),
    sku_id         UUID        NOT NULL,
    reported_by    UUID,
    borrow_item_id UUID,
    description    TEXT,
    image_urls     JSONB,
    status         VARCHAR(15) NOT NULL DEFAULT 'open'
                       CHECK (status IN (
                           'open',        -- Just reported
                           'in_repair',   -- Being repaired
                           'resolved',    -- Fixed, SKU back to available
                           'written_off'  -- Too damaged, permanently removed
                       )),
    resolved_at    TIMESTAMPTZ,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_maint_sku
        FOREIGN KEY (sku_id) REFERENCES equipment_skus(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_maint_reporter
        FOREIGN KEY (reported_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_maint_borrow_item
        FOREIGN KEY (borrow_item_id) REFERENCES borrow_items(id)
        ON DELETE SET NULL ON UPDATE CASCADE
);

COMMENT ON TABLE maintenance_records IS 'History of every damage/repair event per SKU';
