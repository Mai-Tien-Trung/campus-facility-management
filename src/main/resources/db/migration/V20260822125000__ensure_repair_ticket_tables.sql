-- Safety bridge for environments that already migrated past the original
-- repair-ticket bootstrap versions before those files were introduced.
-- This keeps V20260822130000__repair_ticket_phase3_results.sql from failing
-- when repair_tickets / repair_ticket_items are missing.

CREATE TABLE IF NOT EXISTS repair_tickets (
    id                UUID          NOT NULL DEFAULT gen_random_uuid(),
    ticket_code       VARCHAR(40)   NOT NULL,
    title             VARCHAR(255)  NOT NULL,
    notes             TEXT,
    priority          VARCHAR(20)   NOT NULL DEFAULT 'NORMAL',
    location          VARCHAR(300),
    expected_start_at TIMESTAMPTZ,
    vendor_type       VARCHAR(20)   NOT NULL DEFAULT 'INTERNAL',
    vendor_name       VARCHAR(200),
    status            VARCHAR(20)   NOT NULL DEFAULT 'OPEN',
    created_by        UUID          NOT NULL,
    closed_at         TIMESTAMPTZ,
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    deleted_at        TIMESTAMPTZ,

    PRIMARY KEY (id),
    CONSTRAINT uq_repair_tickets_ticket_code UNIQUE (ticket_code),
    CONSTRAINT fk_repair_tickets_created_by
        FOREIGN KEY (created_by) REFERENCES users(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT repair_tickets_status_check
        CHECK (status IN ('OPEN', 'IN_REPAIR', 'CLOSED')),
    CONSTRAINT chk_repair_tickets_priority
        CHECK (priority IN ('LOW', 'NORMAL', 'HIGH')),
    CONSTRAINT chk_repair_tickets_vendor_type
        CHECK (vendor_type IN ('INTERNAL', 'EXTERNAL'))
);

ALTER TABLE repair_tickets
    ADD COLUMN IF NOT EXISTS priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    ADD COLUMN IF NOT EXISTS location VARCHAR(300),
    ADD COLUMN IF NOT EXISTS expected_start_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS vendor_type VARCHAR(20) NOT NULL DEFAULT 'INTERNAL',
    ADD COLUMN IF NOT EXISTS vendor_name VARCHAR(200),
    ADD COLUMN IF NOT EXISTS closed_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS deleted_at TIMESTAMPTZ;

UPDATE repair_tickets
SET priority = 'NORMAL'
WHERE priority IS NULL;

UPDATE repair_tickets
SET vendor_type = 'INTERNAL'
WHERE vendor_type IS NULL;

ALTER TABLE repair_tickets
    ALTER COLUMN priority SET DEFAULT 'NORMAL',
    ALTER COLUMN priority SET NOT NULL,
    ALTER COLUMN vendor_type SET DEFAULT 'INTERNAL',
    ALTER COLUMN vendor_type SET NOT NULL,
    ALTER COLUMN status SET DEFAULT 'OPEN';

CREATE INDEX IF NOT EXISTS idx_repair_tickets_status
    ON repair_tickets (status);

CREATE INDEX IF NOT EXISTS idx_repair_tickets_created_at
    ON repair_tickets (created_at DESC);

CREATE INDEX IF NOT EXISTS idx_repair_tickets_created_by
    ON repair_tickets (created_by);

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_trigger
        WHERE tgname = 'set_updated_at_repair_tickets'
          AND tgrelid = 'repair_tickets'::regclass
    ) THEN
        CREATE TRIGGER set_updated_at_repair_tickets
            BEFORE UPDATE ON repair_tickets
            FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();
    END IF;
END $$;

CREATE TABLE IF NOT EXISTS repair_ticket_items (
    id              UUID          NOT NULL DEFAULT gen_random_uuid(),
    ticket_id       UUID          NOT NULL,
    equipment_id    UUID          NOT NULL,
    management_type VARCHAR(15)   NOT NULL DEFAULT 'BY_SERIAL',
    sku_id          UUID,
    sku_code        VARCHAR(50),
    quantity        INT           NOT NULL DEFAULT 1,
    line_status     VARCHAR(20)   NOT NULL DEFAULT 'PENDING',
    repair_note     TEXT,
    resolved_by     UUID,
    resolved_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT uq_repair_ticket_items_ticket_sku UNIQUE (ticket_id, sku_id),
    CONSTRAINT fk_rti_ticket
        FOREIGN KEY (ticket_id) REFERENCES repair_tickets(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_rti_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_rti_sku
        FOREIGN KEY (sku_id) REFERENCES equipment_skus(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_rti_resolved_by
        FOREIGN KEY (resolved_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_rti_management_type
        CHECK (management_type IN ('BY_SERIAL', 'BY_QUANTITY')),
    CONSTRAINT chk_rti_line_shape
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
        ),
    CONSTRAINT repair_ticket_items_line_status_check
        CHECK (line_status IN ('PENDING', 'IN_REPAIR', 'REPAIRED', 'UNREPAIRABLE'))
);

ALTER TABLE repair_ticket_items
    ALTER COLUMN sku_id DROP NOT NULL,
    ALTER COLUMN sku_code DROP NOT NULL;

ALTER TABLE repair_ticket_items
    ADD COLUMN IF NOT EXISTS management_type VARCHAR(15) NOT NULL DEFAULT 'BY_SERIAL',
    ADD COLUMN IF NOT EXISTS quantity INT NOT NULL DEFAULT 1,
    ADD COLUMN IF NOT EXISTS line_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS repair_note TEXT,
    ADD COLUMN IF NOT EXISTS resolved_by UUID,
    ADD COLUMN IF NOT EXISTS resolved_at TIMESTAMPTZ;

UPDATE repair_ticket_items
SET management_type = 'BY_SERIAL'
WHERE management_type IS NULL;

UPDATE repair_ticket_items
SET quantity = 1
WHERE quantity IS NULL;

UPDATE repair_ticket_items
SET line_status = 'PENDING'
WHERE line_status IS NULL;

ALTER TABLE repair_ticket_items
    ALTER COLUMN management_type SET DEFAULT 'BY_SERIAL',
    ALTER COLUMN management_type SET NOT NULL,
    ALTER COLUMN quantity SET DEFAULT 1,
    ALTER COLUMN quantity SET NOT NULL,
    ALTER COLUMN line_status SET DEFAULT 'PENDING',
    ALTER COLUMN line_status SET NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'uq_repair_ticket_items_ticket_sku'
          AND conrelid = 'repair_ticket_items'::regclass
    ) THEN
        ALTER TABLE repair_ticket_items
            ADD CONSTRAINT uq_repair_ticket_items_ticket_sku UNIQUE (ticket_id, sku_id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_rti_ticket'
          AND conrelid = 'repair_ticket_items'::regclass
    ) THEN
        ALTER TABLE repair_ticket_items
            ADD CONSTRAINT fk_rti_ticket
            FOREIGN KEY (ticket_id) REFERENCES repair_tickets(id)
            ON DELETE CASCADE ON UPDATE CASCADE;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_rti_equipment'
          AND conrelid = 'repair_ticket_items'::regclass
    ) THEN
        ALTER TABLE repair_ticket_items
            ADD CONSTRAINT fk_rti_equipment
            FOREIGN KEY (equipment_id) REFERENCES equipment(id)
            ON DELETE RESTRICT ON UPDATE CASCADE;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_rti_sku'
          AND conrelid = 'repair_ticket_items'::regclass
    ) THEN
        ALTER TABLE repair_ticket_items
            ADD CONSTRAINT fk_rti_sku
            FOREIGN KEY (sku_id) REFERENCES equipment_skus(id)
            ON DELETE RESTRICT ON UPDATE CASCADE;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_rti_resolved_by'
          AND conrelid = 'repair_ticket_items'::regclass
    ) THEN
        ALTER TABLE repair_ticket_items
            ADD CONSTRAINT fk_rti_resolved_by
            FOREIGN KEY (resolved_by) REFERENCES users(id)
            ON DELETE SET NULL ON UPDATE CASCADE;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_rti_management_type'
          AND conrelid = 'repair_ticket_items'::regclass
    ) THEN
        ALTER TABLE repair_ticket_items
            ADD CONSTRAINT chk_rti_management_type
            CHECK (management_type IN ('BY_SERIAL', 'BY_QUANTITY'));
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'chk_rti_line_shape'
          AND conrelid = 'repair_ticket_items'::regclass
    ) THEN
        ALTER TABLE repair_ticket_items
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
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'repair_ticket_items_line_status_check'
          AND conrelid = 'repair_ticket_items'::regclass
    ) THEN
        ALTER TABLE repair_ticket_items
            ADD CONSTRAINT repair_ticket_items_line_status_check
            CHECK (line_status IN ('PENDING', 'IN_REPAIR', 'REPAIRED', 'UNREPAIRABLE'));
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_rti_ticket
    ON repair_ticket_items (ticket_id);

CREATE INDEX IF NOT EXISTS idx_rti_sku
    ON repair_ticket_items (sku_id);

CREATE INDEX IF NOT EXISTS idx_rti_equipment
    ON repair_ticket_items (equipment_id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_rti_ticket_qty_equipment
    ON repair_ticket_items (ticket_id, equipment_id)
    WHERE management_type = 'BY_QUANTITY';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_trigger
        WHERE tgname = 'set_updated_at_repair_ticket_items'
          AND tgrelid = 'repair_ticket_items'::regclass
    ) THEN
        CREATE TRIGGER set_updated_at_repair_ticket_items
            BEFORE UPDATE ON repair_ticket_items
            FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();
    END IF;
END $$;

COMMENT ON TABLE repair_tickets
    IS 'Phiếu sửa chữa — Admin gom thiết bị hỏng để xử lý';

COMMENT ON TABLE repair_ticket_items
    IS 'Dòng thiết bị/SKU hỏng gắn vào phiếu sửa chữa';
