-- ======================================================================
-- V20260718000000__create_borrow_extension_and_schedule_conflicts.sql
--
-- Borrow Extension feature:
--   1. borrow_extension_requests            — user requests to push a
--                                              borrow's expected_return_date later
--   2. borrow_extension_blockers            — overlapping DRAFT borrows the
--                                              extension is waiting on (wait list)
--   3. borrow_schedule_conflicts            — persisted conflict raised when an
--                                              extension overlaps PENDING borrows
--   4. borrow_schedule_conflict_participants — the extension + PENDING lines
--                                              taking part in a conflict
-- ======================================================================

-- 1. Extension requests -------------------------------------------------
CREATE TABLE borrow_extension_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE,

    borrow_request_id UUID NOT NULL REFERENCES borrow_requests(id),
    user_id UUID NOT NULL REFERENCES users(id),
    original_return_date TIMESTAMP WITH TIME ZONE NOT NULL,
    new_return_date TIMESTAMP WITH TIME ZONE NOT NULL,
    reason VARCHAR(500),
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    reject_reason VARCHAR(500),
    decided_at TIMESTAMP WITH TIME ZONE,
    decided_by UUID REFERENCES users(id),

    CONSTRAINT chk_borrow_extension_status
        CHECK (status IN ('PENDING', 'IN_CONFLICT', 'APPROVED', 'REJECTED'))
);

CREATE INDEX idx_borrow_extension_borrow_request_id
    ON borrow_extension_requests(borrow_request_id);
CREATE INDEX idx_borrow_extension_user_id
    ON borrow_extension_requests(user_id);
CREATE INDEX idx_borrow_extension_status
    ON borrow_extension_requests(status);

-- Only one open (PENDING or IN_CONFLICT) extension per borrow request.
CREATE UNIQUE INDEX uq_borrow_extension_open_per_borrow
    ON borrow_extension_requests(borrow_request_id)
    WHERE status IN ('PENDING', 'IN_CONFLICT') AND deleted_at IS NULL;

-- 2. DRAFT wait list ----------------------------------------------------
CREATE TABLE borrow_extension_blockers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE,

    extension_id UUID NOT NULL REFERENCES borrow_extension_requests(id),
    blocking_borrow_request_id UUID NOT NULL REFERENCES borrow_requests(id),

    CONSTRAINT uq_borrow_extension_blocker
        UNIQUE (extension_id, blocking_borrow_request_id)
);

CREATE INDEX idx_borrow_extension_blocker_extension_id
    ON borrow_extension_blockers(extension_id);
CREATE INDEX idx_borrow_extension_blocker_blocking_id
    ON borrow_extension_blockers(blocking_borrow_request_id);

-- 3. Persisted schedule conflicts --------------------------------------
CREATE TABLE borrow_schedule_conflicts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE,

    extension_id UUID NOT NULL REFERENCES borrow_extension_requests(id),
    equipment_id UUID NOT NULL REFERENCES equipment(id),
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    overlap_start TIMESTAMP WITH TIME ZONE NOT NULL,
    overlap_end TIMESTAMP WITH TIME ZONE NOT NULL,
    shortage INTEGER NOT NULL DEFAULT 0,
    total_demand INTEGER NOT NULL DEFAULT 0,
    effective_supply INTEGER NOT NULL DEFAULT 0,
    decision_note VARCHAR(500),
    resolved_by UUID REFERENCES users(id),
    resolved_at TIMESTAMP WITH TIME ZONE,

    CONSTRAINT chk_borrow_schedule_conflict_status
        CHECK (status IN ('OPEN', 'RESOLVED'))
);

CREATE INDEX idx_borrow_schedule_conflict_extension_id
    ON borrow_schedule_conflicts(extension_id);
CREATE INDEX idx_borrow_schedule_conflict_status
    ON borrow_schedule_conflicts(status);

-- 4. Conflict participants ---------------------------------------------
CREATE TABLE borrow_schedule_conflict_participants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP WITH TIME ZONE,

    conflict_id UUID NOT NULL REFERENCES borrow_schedule_conflicts(id),
    participant_type VARCHAR(20) NOT NULL,
    borrow_request_id UUID REFERENCES borrow_requests(id),
    detail_id UUID REFERENCES borrow_request_lines(id),
    requested_quantity INTEGER NOT NULL DEFAULT 0,

    CONSTRAINT chk_borrow_conflict_participant_type
        CHECK (participant_type IN ('EXTENSION', 'PENDING_DETAIL'))
);

CREATE INDEX idx_borrow_conflict_participant_conflict_id
    ON borrow_schedule_conflict_participants(conflict_id);
