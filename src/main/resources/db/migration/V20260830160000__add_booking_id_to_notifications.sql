-- Thêm cột booking_id vào notifications để lưu link đến venue booking.
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS booking_id INTEGER;
