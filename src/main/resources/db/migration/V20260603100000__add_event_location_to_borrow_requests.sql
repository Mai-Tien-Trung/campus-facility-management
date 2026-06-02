-- Event venue / room for borrow requests
ALTER TABLE borrow_requests
    ADD COLUMN IF NOT EXISTS event_location VARCHAR(300);

COMMENT ON COLUMN borrow_requests.event_location IS 'Physical location where equipment will be used';
