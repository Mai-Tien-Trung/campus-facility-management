-- V20260808130000__create_borrow_request_histories.sql
-- Lifecycle history for borrow requests (append-only).
-- Separate from borrower_incidents (borrower problem history).

CREATE TABLE borrow_request_histories (
    id                UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    borrow_request_id UUID         NOT NULL REFERENCES borrow_requests(id),
    action            VARCHAR(40)  NOT NULL,
    from_status       VARCHAR(20),
    to_status         VARCHAR(20),
    actor_id          UUID         REFERENCES users(id) ON DELETE SET NULL,
    description       TEXT,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_borrow_request_histories_request_id
    ON borrow_request_histories (borrow_request_id);

CREATE INDEX idx_borrow_request_histories_created_at
    ON borrow_request_histories (created_at DESC);

COMMENT ON TABLE borrow_request_histories IS
    'Append-only lifecycle log of borrow request status transitions. Not borrower incidents.';
