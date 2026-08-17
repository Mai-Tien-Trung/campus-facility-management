-- V20260811120000__create_repair_tickets.sql
-- MVP Repair Ticket: empty OPEN tickets + DAMAGED SKU line items.
-- Does NOT replace orphan maintenance_records; inventory status is unchanged on add/remove.

CREATE TABLE repair_tickets (
    id           UUID         NOT NULL DEFAULT gen_random_uuid(),
    ticket_code  VARCHAR(40)  NOT NULL,
    title        VARCHAR(255) NOT NULL,
    notes        TEXT,
    status       VARCHAR(20)  NOT NULL DEFAULT 'OPEN'
                     CHECK (status IN ('OPEN')),
    created_by   UUID         NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    deleted_at   TIMESTAMPTZ,

    PRIMARY KEY (id),
    CONSTRAINT uq_repair_tickets_ticket_code UNIQUE (ticket_code),
    CONSTRAINT fk_repair_tickets_created_by
        FOREIGN KEY (created_by) REFERENCES users(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE INDEX idx_repair_tickets_status     ON repair_tickets (status);
CREATE INDEX idx_repair_tickets_created_at ON repair_tickets (created_at DESC);
CREATE INDEX idx_repair_tickets_created_by ON repair_tickets (created_by);

CREATE TRIGGER set_updated_at_repair_tickets
    BEFORE UPDATE ON repair_tickets
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE  repair_tickets             IS 'Phiếu sửa chữa — Admin gom thiết bị hỏng để xử lý';
COMMENT ON COLUMN repair_tickets.ticket_code IS 'Mã phiếu hiển thị, VD: RP-20260811-143022-A1B2';
COMMENT ON COLUMN repair_tickets.status      IS 'MVP: chỉ OPEN; sẽ mở rộng IN_REPAIR/CLOSED sau';

CREATE TABLE repair_ticket_items (
    id           UUID        NOT NULL DEFAULT gen_random_uuid(),
    ticket_id    UUID        NOT NULL,
    equipment_id UUID        NOT NULL,
    sku_id       UUID        NOT NULL,
    sku_code     VARCHAR(50) NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),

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
        ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE INDEX idx_rti_ticket ON repair_ticket_items (ticket_id);
CREATE INDEX idx_rti_sku    ON repair_ticket_items (sku_id);

CREATE TRIGGER set_updated_at_repair_ticket_items
    BEFORE UPDATE ON repair_ticket_items
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE  repair_ticket_items          IS 'Dòng SKU hỏng gắn vào phiếu sửa chữa';
COMMENT ON COLUMN repair_ticket_items.sku_code IS 'Cache mã SKU lúc thêm vào phiếu';
