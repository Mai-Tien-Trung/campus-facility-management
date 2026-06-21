-- Add credibility_tokens column to users table
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS credibility_tokens INTEGER NOT NULL DEFAULT 100;

COMMENT ON COLUMN users.credibility_tokens IS 'User credibility score (0-100). Deducted for misbehavior, restored when penalties expire.';

-- Create venue_booking_penalties table
CREATE TABLE IF NOT EXISTS venue_booking_penalties (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    venue_booking_id INTEGER,
    tokens_deducted INTEGER NOT NULL,
    reason VARCHAR(500) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    is_restored BOOLEAN NOT NULL DEFAULT FALSE,
    restored_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_venue_booking_penalties_user_id
        FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_venue_booking_penalties_venue_booking_id
        FOREIGN KEY (venue_booking_id) REFERENCES venue_bookings(id) ON DELETE SET NULL,
    CONSTRAINT chk_tokens_deducted_positive
        CHECK (tokens_deducted > 0)
);

-- Index for querying active penalties (not yet restored)
CREATE INDEX IF NOT EXISTS idx_venue_booking_penalties_active
    ON venue_booking_penalties(user_id, is_restored)
    WHERE is_restored = FALSE;

-- Index for expiry job (find penalties ready to restore)
CREATE INDEX IF NOT EXISTS idx_venue_booking_penalties_expires_at
    ON venue_booking_penalties(expires_at, is_restored)
    WHERE is_restored = FALSE;

COMMENT ON TABLE venue_booking_penalties IS 'Tracks individual credibility penalties for venue booking violations. Each penalty expires independently.';