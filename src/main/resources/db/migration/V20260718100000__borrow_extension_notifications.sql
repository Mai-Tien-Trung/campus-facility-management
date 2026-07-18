-- Extend in-app notification types for borrow extension workflow
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;

ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'new_borrow',
    'approved',
    'rejected',
    'pending_verify',
    'returned',
    'NEW_BORROW_REQUEST',
    'BORROW_RETURNING',
    'BORROW_CANCELLED',
    'STALE_PENDING_REMINDER',
    'BORROW_APPROVED',
    'BORROW_REJECTED',
    'BORROW_HANDOVER',
    'BORROW_NOT_COLLECTED',
    'RETURN_CONFIRMED',
    'PICKUP_REMINDER',
    'BORROW_EXTENSION_APPROVED',
    'BORROW_EXTENSION_REJECTED',
    'EXTENSION_CONFLICT'
));

-- Idempotency: one email per extension + type + recipient
CREATE TABLE borrow_extension_email_sent (
    id                UUID         NOT NULL DEFAULT gen_random_uuid(),
    extension_id      UUID         NOT NULL REFERENCES borrow_extension_requests(id) ON DELETE CASCADE,
    email_type        VARCHAR(50)  NOT NULL,
    recipient_email   VARCHAR(150) NOT NULL,
    sent_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uq_borrow_extension_email_sent
    ON borrow_extension_email_sent (extension_id, email_type, recipient_email);

-- Idempotency: one in-app notification per extension + type + user
CREATE TABLE borrow_extension_inapp_sent (
    id                UUID         NOT NULL DEFAULT gen_random_uuid(),
    extension_id      UUID         NOT NULL REFERENCES borrow_extension_requests(id) ON DELETE CASCADE,
    notification_type VARCHAR(50)  NOT NULL,
    user_id           UUID         NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    sent_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    PRIMARY KEY (id)
);

CREATE UNIQUE INDEX uq_borrow_extension_inapp_sent
    ON borrow_extension_inapp_sent (extension_id, notification_type, user_id);
