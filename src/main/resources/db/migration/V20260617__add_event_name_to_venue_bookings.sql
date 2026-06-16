-- Add eventName column to venue_bookings table
ALTER TABLE venue_bookings
    ADD COLUMN event_name VARCHAR(255);

-- Create index on event_name for future queries
CREATE INDEX idx_venue_bookings_event_name ON venue_bookings(event_name);