-- Idempotency log for borrow workflow emails.
-- Prevents duplicate one-shot sends and powers reminder cooldown checks.
CREATE TABLE borrow_email_sent (
    id                UUID         NOT NULL DEFAULT uuid_generate_v4(),
    borrow_request_id UUID         NOT NULL,
    email_type        VARCHAR(50)  NOT NULL,
    recipient_email   VARCHAR(150) NOT NULL,
    sent_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    PRIMARY KEY (id),
    CONSTRAINT fk_borrow_email_sent_request
        FOREIGN KEY (borrow_request_id) REFERENCES borrow_requests(id)
        ON DELETE CASCADE ON UPDATE CASCADE
);

-- One-shot emails: enforce single send per (request, type, recipient).
-- Reminder emails (admin stale pending, user pickup reminder) bypass this constraint
-- by appending a date-bucket suffix to email_type (e.g. 'A3:2026-06-02').
CREATE UNIQUE INDEX uq_borrow_email_sent_one_shot
    ON borrow_email_sent (borrow_request_id, email_type, recipient_email);

CREATE INDEX idx_borrow_email_sent_request
    ON borrow_email_sent (borrow_request_id);

COMMENT ON TABLE  borrow_email_sent IS 'Per-recipient log of borrow workflow emails — prevents duplicates';
COMMENT ON COLUMN borrow_email_sent.email_type IS 'BorrowEmailType enum name; reminders use "TYPE:yyyy-MM-dd" buckets';
