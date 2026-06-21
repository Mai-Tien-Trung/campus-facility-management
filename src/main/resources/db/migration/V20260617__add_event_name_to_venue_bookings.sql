-- Add eventName column to venue_bookings table only if it doesn't exist
ALTER TABLE venue_bookings
    ADD COLUMN IF NOT EXISTS event_name VARCHAR(255);

-- Create index on event_name safely using IF NOT EXISTS
CREATE INDEX IF NOT EXISTS idx_venue_bookings_event_name ON venue_bookings(event_name);