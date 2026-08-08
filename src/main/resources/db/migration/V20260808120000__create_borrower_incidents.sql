-- V20260808120000__create_borrower_incidents.sql
-- Creates the borrower_incidents table for tracking per-borrower incident history.
-- Incident types: NOT_COLLECTED, OVERDUE, DAMAGED, LOST.

CREATE TABLE borrower_incidents (
    id                       UUID        NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    user_id                  UUID        NOT NULL REFERENCES users(id),
    borrow_request_id        UUID        NOT NULL REFERENCES borrow_requests(id),
    borrow_request_detail_id UUID,
    equipment_id             UUID,
    sku_id                   UUID,
    type                     VARCHAR(20) NOT NULL
        CHECK (type IN ('NOT_COLLECTED', 'OVERDUE', 'DAMAGED', 'LOST')),
    quantity                 INT         NOT NULL DEFAULT 1 CHECK (quantity >= 0),
    description              TEXT,
    occurred_at              TIMESTAMPTZ NOT NULL,
    created_by               UUID,
    created_at               TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_borrower_incidents_user_id         ON borrower_incidents (user_id);
CREATE INDEX idx_borrower_incidents_borrow_request  ON borrower_incidents (borrow_request_id);
CREATE INDEX idx_borrower_incidents_type            ON borrower_incidents (type);
CREATE INDEX idx_borrower_incidents_occurred_at     ON borrower_incidents (occurred_at DESC);

-- Unique constraints to prevent duplicate incidents for the same business event:
-- One NOT_COLLECTED or OVERDUE incident per borrow request.
CREATE UNIQUE INDEX uq_borrower_incidents_not_collected
    ON borrower_incidents (borrow_request_id)
    WHERE type = 'NOT_COLLECTED';

CREATE UNIQUE INDEX uq_borrower_incidents_overdue
    ON borrower_incidents (borrow_request_id)
    WHERE type = 'OVERDUE';

-- One DAMAGED/LOST per specific SKU per detail (BY_SERIAL).
CREATE UNIQUE INDEX uq_borrower_incidents_sku_damaged
    ON borrower_incidents (borrow_request_detail_id, sku_id)
    WHERE type = 'DAMAGED' AND sku_id IS NOT NULL;

CREATE UNIQUE INDEX uq_borrower_incidents_sku_lost
    ON borrower_incidents (borrow_request_detail_id, sku_id)
    WHERE type = 'LOST' AND sku_id IS NOT NULL;
