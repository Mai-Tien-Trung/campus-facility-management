-- Theo dõi cách booking được hoàn thành để phân biệt người dùng chủ động
-- check-out với hệ thống tự hoàn thành khi hết giờ đặt.
ALTER TABLE venue_bookings
    ADD COLUMN IF NOT EXISTS checkout_type VARCHAR(20);

ALTER TABLE venue_bookings
    ADD COLUMN IF NOT EXISTS checked_out_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE venue_bookings
    ADD COLUMN IF NOT EXISTS checkout_note VARCHAR(500);

-- Các bản ghi COMPLETED cũ chỉ có thể được tạo qua API check-out thủ công.
-- Không suy đoán checked_out_at vì phiên bản cũ chưa lưu thời điểm thao tác.
UPDATE venue_bookings
SET checkout_type = 'MANUAL',
    checkout_note = 'Đơn cũ: Hệ thống chưa lưu thời điểm người dùng check-out.'
WHERE status = 'COMPLETED'
  AND checkout_type IS NULL;

ALTER TABLE venue_bookings
    DROP CONSTRAINT IF EXISTS chk_venue_bookings_checkout_type;

ALTER TABLE venue_bookings
    ADD CONSTRAINT chk_venue_bookings_checkout_type
        CHECK (checkout_type IS NULL OR checkout_type IN ('MANUAL', 'AUTO'));

-- Tăng tốc scheduler tìm các booking đã check-in nhưng quá endTime.
CREATE INDEX IF NOT EXISTS idx_venue_bookings_auto_completion
    ON venue_bookings (end_time)
    WHERE status = 'CONFIRMED' AND check_in_status = 'CHECKED_IN';
