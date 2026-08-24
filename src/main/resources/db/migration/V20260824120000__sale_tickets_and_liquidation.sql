-- Phase 5: sale tickets (multi-equipment liquidation) + liquidation records.

CREATE TABLE sale_tickets (
    id               UUID           NOT NULL DEFAULT gen_random_uuid(),
    ticket_code      VARCHAR(40)    NOT NULL,
    title            VARCHAR(255)   NOT NULL,
    buyer            VARCHAR(200),
    sold_at          TIMESTAMPTZ,
    total_sale_price NUMERIC(14, 2),
    notes            TEXT,
    status           VARCHAR(20)    NOT NULL DEFAULT 'OPEN'
                         CHECK (status IN ('OPEN', 'COMPLETED')),
    created_by       UUID           NOT NULL,
    completed_at     TIMESTAMPTZ,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT NOW(),
    deleted_at       TIMESTAMPTZ,

    PRIMARY KEY (id),
    CONSTRAINT uq_sale_tickets_ticket_code UNIQUE (ticket_code),
    CONSTRAINT fk_sale_tickets_created_by
        FOREIGN KEY (created_by) REFERENCES users(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE INDEX idx_sale_tickets_status     ON sale_tickets (status);
CREATE INDEX idx_sale_tickets_created_at ON sale_tickets (created_at DESC);
CREATE INDEX idx_sale_tickets_sold_at    ON sale_tickets (sold_at DESC NULLS LAST);

CREATE TRIGGER set_updated_at_sale_tickets
    BEFORE UPDATE ON sale_tickets
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE sale_tickets IS 'Phiếu bán/thanh lý — gom nhiều thiết bị FOR_SALE trước khi ghi nhận bán';

CREATE TABLE sale_ticket_items (
    id              UUID          NOT NULL DEFAULT gen_random_uuid(),
    ticket_id       UUID          NOT NULL,
    equipment_id    UUID          NOT NULL,
    management_type VARCHAR(15)   NOT NULL
                        CHECK (management_type IN ('BY_SERIAL', 'BY_QUANTITY')),
    sku_id          UUID,
    sku_code        VARCHAR(50),
    quantity        INT           NOT NULL DEFAULT 1 CHECK (quantity >= 1),
    line_sale_price NUMERIC(14, 2),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_sti_ticket
        FOREIGN KEY (ticket_id) REFERENCES sale_tickets(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_sti_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_sti_sku
        FOREIGN KEY (sku_id) REFERENCES equipment_skus(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
);

CREATE INDEX idx_sti_ticket    ON sale_ticket_items (ticket_id);
CREATE INDEX idx_sti_sku       ON sale_ticket_items (sku_id);
CREATE INDEX idx_sti_equipment ON sale_ticket_items (equipment_id);

CREATE TRIGGER set_updated_at_sale_ticket_items
    BEFORE UPDATE ON sale_ticket_items
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE sale_ticket_items IS 'Dòng thiết bị/SKU chờ bán trên phiếu thanh lý';

CREATE TABLE liquidation_records (
    id                    UUID          NOT NULL DEFAULT gen_random_uuid(),
    sale_ticket_id        UUID          NOT NULL,
    sale_ticket_item_id   UUID          NOT NULL,
    management_type       VARCHAR(15)   NOT NULL
                              CHECK (management_type IN ('BY_SERIAL', 'BY_QUANTITY')),
    equipment_id          UUID          NOT NULL,
    sku_id                UUID,
    sku_code              VARCHAR(50),
    quantity              INT           NOT NULL DEFAULT 1 CHECK (quantity >= 1),
    sale_price            NUMERIC(14, 2),
    buyer                 VARCHAR(200),
    sold_at               TIMESTAMPTZ   NOT NULL,
    notes                 TEXT,
    created_by            UUID,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_lr_sale_ticket
        FOREIGN KEY (sale_ticket_id) REFERENCES sale_tickets(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_lr_sale_ticket_item
        FOREIGN KEY (sale_ticket_item_id) REFERENCES sale_ticket_items(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_lr_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_lr_sku
        FOREIGN KEY (sku_id) REFERENCES equipment_skus(id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT fk_lr_created_by
        FOREIGN KEY (created_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE
);

CREATE INDEX idx_lr_sale_ticket  ON liquidation_records (sale_ticket_id);
CREATE INDEX idx_lr_equipment    ON liquidation_records (equipment_id);
CREATE INDEX idx_lr_sku          ON liquidation_records (sku_id);
CREATE INDEX idx_lr_sold_at      ON liquidation_records (sold_at DESC);

CREATE TRIGGER set_updated_at_liquidation_records
    BEFORE UPDATE ON liquidation_records
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

COMMENT ON TABLE liquidation_records IS 'Bản ghi bán/thanh lý bất biến — tạo khi hoàn tất phiếu bán';
