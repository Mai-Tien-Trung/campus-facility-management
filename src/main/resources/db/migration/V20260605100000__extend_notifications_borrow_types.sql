-- Phase 2: extend in-app notification types for full borrow workflow + idempotency log

ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
ALTER TABLE notifications ALTER COLUMN type TYPE VARCHAR(50);

ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    -- Legacy (lowercase) — kept for any existing rows
    'new_borrow',
    'approved',
    'rejected',
    'pending_verify',
    'returned',
    -- Borrow workflow (UPPERCASE — matches FE + SSE)
    'NEW_BORROW_REQUEST',
    'BORROW_RETURNING',
    'BORROW_CANCELLED',
    'STALE_PENDING_REMINDER',
    'BORROW_APPROVED',
    'BORROW_REJECTED',
    'BORROW_HANDOVER',
    'BORROW_NOT_COLLECTED',
    'RETURN_CONFIRMED',
    'PICKUP_REMINDER'
));

CREATE TABLE borrow_inapp_sent (
    id                UUID         NOT NULL DEFAULT uuid_generate_v4(),
    borrow_request_id UUID         NOT NULL,
    notification_type VARCHAR(50)  NOT NULL,
    user_id           UUID         NOT NULL,
    sent_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_borrow_inapp_sent_request
        FOREIGN KEY (borrow_request_id) REFERENCES borrow_requests(id)
        ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_borrow_inapp_sent_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE UNIQUE INDEX uq_borrow_inapp_sent
    ON borrow_inapp_sent (borrow_request_id, notification_type, user_id);

COMMENT ON TABLE borrow_inapp_sent IS 'Idempotency for in-app + SSE borrow notifications per user';
