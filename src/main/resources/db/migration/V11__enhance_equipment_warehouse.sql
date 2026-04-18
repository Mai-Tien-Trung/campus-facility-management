-- ============================================================
-- V11: Enhance Equipment Warehouse
-- - Add equipment_categories table
-- - Add equipment_brands table
-- - Upgrade equipment table: management_type, category_id FK, brand_id FK
-- - Add equipment_audits table
-- ============================================================

-- ── 1. EQUIPMENT CATEGORIES ──────────────────────────────────
CREATE TABLE equipment_categories (
    id          UUID         NOT NULL DEFAULT uuid_generate_v4(),
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    UNIQUE (name)
);

CREATE TRIGGER set_updated_at_equipment_categories
    BEFORE UPDATE ON equipment_categories
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE equipment_categories IS 'Master list of equipment categories (e.g. Chair, Table, Electronics)';

-- ── 2. EQUIPMENT BRANDS ──────────────────────────────────────
CREATE TABLE equipment_brands (
    id         UUID        NOT NULL DEFAULT uuid_generate_v4(),
    name       VARCHAR(100) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    UNIQUE (name)
);

CREATE TRIGGER set_updated_at_equipment_brands
    BEFORE UPDATE ON equipment_brands
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE equipment_brands IS 'Master list of equipment brands (e.g. TCL, The One, Ocean)';

-- ── 3. SEED DEFAULT CATEGORIES & BRANDS ─────────────────────
-- Categories mapped from existing seed data
INSERT INTO equipment_categories (id, name, description) VALUES
    ('10000000-0000-0000-0000-000000000001', 'Projector',   'Projectors and display devices'),
    ('10000000-0000-0000-0000-000000000002', 'Audio',       'Microphones, speakers and audio equipment'),
    ('10000000-0000-0000-0000-000000000003', 'Camera',      'Cameras and recording devices'),
    ('10000000-0000-0000-0000-000000000004', 'Chair',       'All types of chairs'),
    ('10000000-0000-0000-0000-000000000005', 'Table',       'All types of tables'),
    ('10000000-0000-0000-0000-000000000006', 'TV',          'Televisions and large displays'),
    ('10000000-0000-0000-0000-000000000007', 'Tableware',   'Cups, glasses, trays and linens'),
    ('10000000-0000-0000-0000-000000000008', 'Decoration',  'Flowers, name plates and decorative items'),
    ('10000000-0000-0000-0000-000000000009', 'Whiteboard',  'Mobile whiteboards and flipcharts'),
    ('10000000-0000-0000-0000-000000000010', 'Shelf',       'Wooden and ceramic shelves');

-- Brands mapped from the product list
INSERT INTO equipment_brands (id, name) VALUES
    ('20000000-0000-0000-0000-000000000001', 'TCL'),
    ('20000000-0000-0000-0000-000000000002', 'The One'),
    ('20000000-0000-0000-0000-000000000003', 'Xuân Hoà'),
    ('20000000-0000-0000-0000-000000000004', 'Ocean'),
    ('20000000-0000-0000-0000-000000000005', 'Gia công xưởng'),
    ('20000000-0000-0000-0000-000000000006', 'N/A');

-- ── 4. UPGRADE equipment TABLE ───────────────────────────────
-- 4a. Add management_type column (default by_serial to match existing SKU data)
ALTER TABLE equipment
    ADD COLUMN management_type VARCHAR(15) NOT NULL DEFAULT 'by_serial'
        CHECK (management_type IN ('by_serial', 'by_quantity'));

-- 4b. Add category_id FK (nullable first, populate, then constrain)
ALTER TABLE equipment
    ADD COLUMN category_id UUID;

-- 4c. Add brand_id FK (nullable — some items have no brand)
ALTER TABLE equipment
    ADD COLUMN brand_id UUID;

-- 4d. Map the 3 existing seed equipment rows to their category
UPDATE equipment
SET category_id = '10000000-0000-0000-0000-000000000001'
WHERE id = '00000000-0000-0000-0001-000000000001';  -- Epson Projector

UPDATE equipment
SET category_id = '10000000-0000-0000-0000-000000000002'
WHERE id = '00000000-0000-0000-0001-000000000002';  -- Shure Microphone

UPDATE equipment
SET category_id = '10000000-0000-0000-0000-000000000003'
WHERE id = '00000000-0000-0000-0001-000000000003';  -- Sony Camera

-- 4e. Drop the old free-text category column (now replaced by FK)
ALTER TABLE equipment DROP COLUMN category;

-- 4f. Apply FK constraints
ALTER TABLE equipment
    ADD CONSTRAINT fk_equipment_category
        FOREIGN KEY (category_id) REFERENCES equipment_categories(id)
        ON DELETE SET NULL ON UPDATE CASCADE;

ALTER TABLE equipment
    ADD CONSTRAINT fk_equipment_brand
        FOREIGN KEY (brand_id) REFERENCES equipment_brands(id)
        ON DELETE SET NULL ON UPDATE CASCADE;

COMMENT ON COLUMN equipment.management_type IS 'by_serial = track each unit by SKU code; by_quantity = track by count only (e.g. tablecloths)';
COMMENT ON COLUMN equipment.category_id     IS 'FK to equipment_categories; NULL = uncategorised';
COMMENT ON COLUMN equipment.brand_id        IS 'FK to equipment_brands; NULL = no brand / N/A';

-- ── 5. EQUIPMENT AUDITS ──────────────────────────────────────
-- Records every manual stock adjustment (discrepancy correction, write-off, new purchase entry)
CREATE TABLE equipment_audits (
    id             UUID NOT NULL DEFAULT uuid_generate_v4(),
    equipment_id   UUID NOT NULL,
    previous_qty   INT  NOT NULL,
    new_qty        INT  NOT NULL,
    reason         TEXT NOT NULL,
    created_by     UUID,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_audit_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_audit_created_by
        FOREIGN KEY (created_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE
);

COMMENT ON TABLE  equipment_audits            IS 'Manual stock adjustment log; one row per correction event';
COMMENT ON COLUMN equipment_audits.reason     IS 'Admin-written reason, e.g. "Lost 1 unit during inventory check"';
COMMENT ON COLUMN equipment_audits.created_by IS 'Admin who performed the adjustment; NULL if account deleted';
