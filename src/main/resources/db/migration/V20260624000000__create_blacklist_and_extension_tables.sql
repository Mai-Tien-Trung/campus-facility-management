-- Create user_blacklist table for blocking users with zero credibility
CREATE TABLE user_blacklist (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE,
    
    user_id UUID NOT NULL UNIQUE REFERENCES users(id),
    reason VARCHAR(500) NOT NULL,
    blacklisted_by UUID,
    expires_at TIMESTAMP WITH TIME ZONE,
    is_permanent BOOLEAN NOT NULL DEFAULT FALSE
);

-- Index for fast lookup
CREATE INDEX idx_user_blacklist_user_id ON user_blacklist(user_id);
CREATE INDEX idx_user_blacklist_expires_at ON user_blacklist(expires_at) WHERE expires_at IS NOT NULL;

-- Create booking_extension_requests table for booking extension workflow
CREATE TABLE booking_extension_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE,
    
    booking_id INTEGER NOT NULL REFERENCES venue_bookings(id),
    user_id UUID NOT NULL REFERENCES users(id),
    new_end_time TIMESTAMP WITH TIME ZONE NOT NULL,
    reason VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
);

-- Index for fast lookup
CREATE INDEX idx_booking_extension_booking_id ON booking_extension_requests(booking_id);
CREATE INDEX idx_booking_extension_user_id ON booking_extension_requests(user_id);
CREATE INDEX idx_booking_extension_status ON booking_extension_requests(status);
