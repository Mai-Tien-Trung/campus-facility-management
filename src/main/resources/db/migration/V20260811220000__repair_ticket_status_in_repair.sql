-- Phase 2: allow repair ticket status IN_REPAIR.

ALTER TABLE repair_tickets
    DROP CONSTRAINT IF EXISTS repair_tickets_status_check;

ALTER TABLE repair_tickets
    ADD CONSTRAINT repair_tickets_status_check
        CHECK (status IN ('OPEN', 'IN_REPAIR'));

COMMENT ON COLUMN repair_tickets.status IS 'OPEN = đang gom thiết bị; IN_REPAIR = đã bắt đầu sửa chữa';
