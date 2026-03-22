-- Equipment catalog — one row per equipment TYPE (not per physical unit)
CREATE TABLE equipment (
    id                 UUID         NOT NULL DEFAULT uuid_generate_v4(),
    name               VARCHAR(150) NOT NULL,
    category           VARCHAR(80)  NOT NULL,
    description        TEXT,
    image_url          TEXT,
    total_quantity     INT          NOT NULL DEFAULT 0,
    available_quantity INT          NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT chk_equipment_qty
        CHECK (available_quantity >= 0 AND total_quantity >= 0)
);

CREATE TRIGGER set_updated_at_equipment
    BEFORE UPDATE ON equipment
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE  equipment                    IS 'Equipment catalog — one row per equipment type';
COMMENT ON COLUMN equipment.available_quantity IS 'Updated whenever an SKU changes status';

-- Equipment SKUs — one row per PHYSICAL UNIT
-- e.g. 5 microphones = 5 rows with MIC-001 to MIC-005
CREATE TABLE equipment_skus (
    id           UUID        NOT NULL DEFAULT uuid_generate_v4(),
    equipment_id UUID        NOT NULL,
    sku_code     VARCHAR(50) NOT NULL,
    status       VARCHAR(15) NOT NULL DEFAULT 'available'
                     CHECK (status IN (
                         'available',    -- Ready to borrow
                         'borrowed',     -- Currently borrowed
                         'damaged',      -- Damaged — NOT added back to stock
                         'maintenance'   -- Under repair
                     )),
    notes        TEXT,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    UNIQUE (sku_code),
    CONSTRAINT fk_sku_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE TRIGGER set_updated_at_equipment_skus
    BEFORE UPDATE ON equipment_skus
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE  equipment_skus        IS 'Each row = 1 physical unit (5 mics = 5 rows)';
COMMENT ON COLUMN equipment_skus.status IS 'damaged = NOT added back to available_quantity on return';
