-- ======================================================================
-- V20260707000000__enhance_booking_extension_requests.sql
--
-- Enhances the booking_extension_requests table to capture the full
-- audit trail of an extension decision:
--
--   1. original_end_time  — snapshot of the booking's end-time AT submission
--                            (so the audit row stays accurate even after the
--                            booking's endTime is mutated on approval)
--   2. decided_at         — when an admin made the decision (nullable;
--                            null while still PENDING)
--   3. decided_by         — admin user id (FK to users) who decided
--   4. admin_note         — admin's note / reason for the decision (was
--                            previously only logged, not persisted)
--
-- Also enforces the status column values at the DB level via a CHECK
-- constraint and adds an index for the (decided_by) FK lookups.
-- ======================================================================

-- 1. Add the columns (all safe — additive migration)
ALTER TABLE booking_extension_requests
    ADD COLUMN original_end_time TIMESTAMP WITH TIME ZONE,
    ADD COLUMN decided_at        TIMESTAMP WITH TIME ZONE,
    ADD COLUMN decided_by        UUID REFERENCES users(id),
    ADD COLUMN admin_note        VARCHAR(500);

-- 2. Backfill original_end_time for legacy rows that pre-date this migration.
--    We snapshot from the parent booking's current endTime. If the parent
--    booking was deleted (FK enforced) we leave NULL — those rows are
--    unrecoverable but kept for audit.
UPDATE booking_extension_requests ber
SET original_end_time = vb.end_time
FROM venue_bookings vb
WHERE ber.booking_id = vb.id
  AND ber.original_end_time IS NULL;

-- 3. Lock down the status enum at DB level.
ALTER TABLE booking_extension_requests
    DROP CONSTRAINT IF EXISTS chk_booking_extension_status;

ALTER TABLE booking_extension_requests
    ADD CONSTRAINT chk_booking_extension_status
    CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'));

-- 4. Add an index on decided_by for "who-decided-what" reporting.
CREATE INDEX IF NOT EXISTS idx_booking_extension_decided_by
    ON booking_extension_requests(decided_by)
    WHERE decided_by IS NOT NULL;
