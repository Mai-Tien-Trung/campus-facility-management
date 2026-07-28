-- PENALTY POLICY CHANGE (2026-07-29)
-- Penalties no longer auto-restore when expires_at passes.
-- Admnins restore via AdminPenaltyController.restorePenalty (manual).
-- The expires_at column is kept as advisory metadata (suggested restore time).
-- The partial index for the auto-restore job is dropped since it is no longer queried.

DROP INDEX IF EXISTS idx_venue_booking_penalties_expires_at;

COMMENT ON COLUMN venue_booking_penalties.expires_at
    IS 'Advisory: suggested time at which an admin MAY restore the penalty. Not auto-restored.';
COMMENT ON COLUMN venue_booking_penalties.is_restored
    IS 'True only when an admin has explicitly restored this penalty (see /admin/penalties/{id}/restore).';
