-- Enrich repair ticket header for professional create/edit forms.
ALTER TABLE repair_tickets
    ADD COLUMN IF NOT EXISTS priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    ADD COLUMN IF NOT EXISTS location VARCHAR(300),
    ADD COLUMN IF NOT EXISTS expected_start_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS vendor_type VARCHAR(20) NOT NULL DEFAULT 'INTERNAL',
    ADD COLUMN IF NOT EXISTS vendor_name VARCHAR(200);

ALTER TABLE repair_tickets
    DROP CONSTRAINT IF EXISTS chk_repair_tickets_priority;
ALTER TABLE repair_tickets
    ADD CONSTRAINT chk_repair_tickets_priority
        CHECK (priority IN ('LOW', 'NORMAL', 'HIGH'));

ALTER TABLE repair_tickets
    DROP CONSTRAINT IF EXISTS chk_repair_tickets_vendor_type;
ALTER TABLE repair_tickets
    ADD CONSTRAINT chk_repair_tickets_vendor_type
        CHECK (vendor_type IN ('INTERNAL', 'EXTERNAL'));

COMMENT ON COLUMN repair_tickets.priority IS 'LOW | NORMAL | HIGH';
COMMENT ON COLUMN repair_tickets.location IS 'Khu vực / campus area thiết bị đang nằm';
COMMENT ON COLUMN repair_tickets.expected_start_at IS 'Thời điểm dự kiến bắt đầu sửa chữa';
COMMENT ON COLUMN repair_tickets.vendor_type IS 'INTERNAL (nội bộ) | EXTERNAL (đơn vị ngoài)';
COMMENT ON COLUMN repair_tickets.vendor_name IS 'Tên đơn vị sửa (bắt buộc khi EXTERNAL, tùy chọn khi INTERNAL)';
