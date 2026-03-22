CREATE TABLE notifications (
    id         UUID         NOT NULL DEFAULT uuid_generate_v4(),
    user_id    UUID         NOT NULL,
    type       VARCHAR(25)  NOT NULL
                   CHECK (type IN (
                       'new_borrow',      -- New request (sent to admin)
                       'approved',        -- Request approved (sent to lecturer)
                       'rejected',        -- Request rejected (sent to lecturer)
                       'pending_verify',  -- Lecturer submitted return (sent to admin)
                       'returned'         -- Admin confirmed return (sent to lecturer)
                   )),
    title      VARCHAR(200) NOT NULL,
    body       TEXT,
    ref_id     UUID,
    ref_type   VARCHAR(10)  CHECK (ref_type IN ('borrow')),
    is_read    BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_notif_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

-- Fast lookup for unread count (bell badge)
CREATE INDEX idx_notif_unread
    ON notifications (user_id, is_read)
    WHERE is_read = FALSE;

COMMENT ON TABLE  notifications         IS 'In-app notifications — independent from email';
COMMENT ON COLUMN notifications.is_read IS 'FALSE = unread, show red badge on bell icon';
