-- V20260602120000 recreated borrow_requests_status_check without NOT_COLLECTED,
-- overwriting the fix from V20260528170000. This migration restores the full list.

ALTER TABLE borrow_requests
    DROP CONSTRAINT IF EXISTS borrow_requests_status_check;

ALTER TABLE borrow_requests
    ADD CONSTRAINT borrow_requests_status_check
        CHECK (status IN (
            'PENDING',
            'APPROVED',
            'REJECTED',
            'BORROWED',
            'NOT_COLLECTED',
            'RETURNING',
            'RETURNED',
            'CANCELLED'
        ));

COMMENT ON COLUMN borrow_requests.status IS
    'PENDING | APPROVED | REJECTED | BORROWED | NOT_COLLECTED | RETURNING | RETURNED | CANCELLED';
