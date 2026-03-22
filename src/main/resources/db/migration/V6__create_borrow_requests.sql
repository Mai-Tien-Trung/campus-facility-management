-- One row per borrow form submission
CREATE TABLE borrow_requests (
    id                   UUID         NOT NULL DEFAULT uuid_generate_v4(),
    user_id              UUID         NOT NULL,
    event_name           VARCHAR(200) NOT NULL,
    borrow_date          DATE         NOT NULL,
    expected_return_date DATE         NOT NULL,
    actual_return_date   DATE,
    user_note            TEXT,
    status               VARCHAR(15)  NOT NULL DEFAULT 'pending'
                             CHECK (status IN (
                                 'pending',     -- Just submitted
                                 'approved',    -- Admin approved + SKUs assigned
                                 'rejected',    -- Admin rejected
                                 'borrowed',    -- Currently borrowed
                                 'returning',   -- Lecturer submitted return, waiting admin verify
                                 'returned',    -- Completed
                                 'cancelled'    -- Cancelled by lecturer (only when pending)
                             )),
    admin_note           TEXT,
    approved_by          UUID,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_borrow_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE RESTRICT ON UPDATE CASCADE,
    CONSTRAINT fk_borrow_admin
        FOREIGN KEY (approved_by) REFERENCES users(id)
        ON DELETE SET NULL ON UPDATE CASCADE,
    CONSTRAINT chk_return_date
        CHECK (expected_return_date > borrow_date)
);

CREATE TRIGGER set_updated_at_borrow_requests
    BEFORE UPDATE ON borrow_requests
    FOR EACH ROW EXECUTE FUNCTION trigger_set_updated_at();

-- What the lecturer WANTS to borrow (type + quantity)
-- SKUs are assigned later when admin approves
CREATE TABLE borrow_request_lines (
    id           UUID NOT NULL DEFAULT uuid_generate_v4(),
    request_id   UUID NOT NULL,
    equipment_id UUID NOT NULL,
    quantity     INT  NOT NULL DEFAULT 1 CHECK (quantity > 0),
    created_at   TIMESTAMPTZ NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_line_request
        FOREIGN KEY (request_id) REFERENCES borrow_requests(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_line_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipment(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
);

-- Actual SKUs assigned after admin approval
-- Admin uses SELECT FOR UPDATE when assigning to prevent race condition
CREATE TABLE borrow_items (
    id                 UUID        NOT NULL DEFAULT uuid_generate_v4(),
    request_id         UUID        NOT NULL,
    sku_id             UUID        NOT NULL,
    return_condition   VARCHAR(10)
                           CHECK (return_condition IN ('good', 'damaged')),
    damage_description TEXT,
    damage_image_urls  JSONB,

    PRIMARY KEY (id),
    CONSTRAINT fk_item_request
        FOREIGN KEY (request_id) REFERENCES borrow_requests(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_item_sku
        FOREIGN KEY (sku_id) REFERENCES equipment_skus(id)
        ON DELETE RESTRICT ON UPDATE CASCADE
);

COMMENT ON TABLE borrow_request_lines IS 'What lecturer wants (type + qty) — SKU assigned on approve';
COMMENT ON TABLE borrow_items         IS 'Actual SKUs assigned after admin approval';
COMMENT ON COLUMN borrow_items.damage_image_urls IS 'JSONB array of Supabase image URLs';
