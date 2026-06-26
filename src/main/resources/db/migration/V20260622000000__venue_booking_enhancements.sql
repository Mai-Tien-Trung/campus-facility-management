-- ============================================================
-- Venue Booking Performance & Feature Enhancements
-- ============================================================

-- Index for venue booking schedule queries (venue_id + time range)
-- Speeds up: GET /venues/{id}/schedule, conflict checks, active booking lookups
CREATE INDEX IF NOT EXISTS idx_venue_bookings_venue_time
    ON venue_bookings (venue_id, start_time, end_time);

-- Index for user booking queries (user_id + status + time)
-- Speeds up: GET /venue-bookings/my, user history lookups
CREATE INDEX IF NOT EXISTS idx_venue_bookings_user_status
    ON venue_bookings (user_id, status, created_at DESC);

-- Index for status-based queries (common filter)
-- Speeds up: GET /venue-bookings/sessions with status filter
CREATE INDEX IF NOT EXISTS idx_venue_bookings_status
    ON venue_bookings (status);

-- Index for NO_SHOW detection scheduler
-- Speeds up: findPotentialNoShows query
CREATE INDEX IF NOT EXISTS idx_venue_bookings_no_show_check
    ON venue_bookings (status, end_time, check_in_status)
    WHERE status = 'CONFIRMED';

-- Index for venue status queries
CREATE INDEX IF NOT EXISTS idx_venues_status
    ON venues (status);

-- ============================================================
-- Add penalty tracking columns to venue_bookings
-- ============================================================

-- Track if late check-in was recorded
ALTER TABLE venue_bookings
ADD COLUMN IF NOT EXISTS is_late_check_in BOOLEAN DEFAULT FALSE;

-- Track late check-in minutes
ALTER TABLE venue_bookings
ADD COLUMN IF NOT EXISTS late_check_in_minutes INTEGER DEFAULT 0;

-- Track if early checkout was recorded
ALTER TABLE venue_bookings
ADD COLUMN IF NOT EXISTS is_early_checkout BOOLEAN DEFAULT FALSE;

-- Track early checkout minutes
ALTER TABLE venue_bookings
ADD COLUMN IF NOT EXISTS early_checkout_minutes INTEGER DEFAULT 0;

-- Track if penalty was applied for this booking
ALTER TABLE venue_bookings
ADD COLUMN IF NOT EXISTS penalty_applied BOOLEAN DEFAULT FALSE;

-- Track penalty tokens deducted (if any)
ALTER TABLE venue_bookings
ADD COLUMN IF NOT EXISTS penalty_tokens INTEGER DEFAULT 0;

-- ============================================================
-- Add edit tracking columns
-- ============================================================

-- Track last edit timestamp
ALTER TABLE venue_bookings
ADD COLUMN IF NOT EXISTS last_edited_at TIMESTAMP WITH TIME ZONE;

-- Track edit count
ALTER TABLE venue_bookings
ADD COLUMN IF NOT EXISTS edit_count INTEGER DEFAULT 0;
