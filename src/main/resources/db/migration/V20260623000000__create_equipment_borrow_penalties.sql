-- Create equipment_borrow_penalties table for tracking credibility penalties in equipment flow
CREATE TABLE equipment_borrow_penalties (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE,
    
    user_id UUID NOT NULL REFERENCES users(id),
    borrow_request_id UUID REFERENCES borrow_requests(id),
    tokens_deducted INTEGER NOT NULL,
    reason VARCHAR(500) NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    is_restored BOOLEAN NOT NULL DEFAULT FALSE,
    restored_at TIMESTAMP WITH TIME ZONE
);

-- Index for fast lookup by user
CREATE INDEX idx_equipment_borrow_penalties_user_id ON equipment_borrow_penalties(user_id);

-- Index for scheduler to find expired penalties
CREATE INDEX idx_equipment_borrow_penalties_expires_at ON equipment_borrow_penalties(expires_at) WHERE is_restored = FALSE;

-- Index for looking up penalties by borrow request
CREATE INDEX idx_equipment_borrow_penalties_borrow_request_id ON equipment_borrow_penalties(borrow_request_id);
