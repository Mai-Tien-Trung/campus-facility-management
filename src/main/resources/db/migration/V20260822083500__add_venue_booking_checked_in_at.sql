-- Lưu mốc check-in thực tế để timeline đơn đặt sảnh phản ánh đúng thứ tự:
-- xác nhận -> check-in -> hoàn thành/trả phòng.
ALTER TABLE venue_bookings
    ADD COLUMN IF NOT EXISTS checked_in_at TIMESTAMP WITH TIME ZONE;

-- Không tự suy đoán dữ liệu cũ từ start_time hoặc late_check_in_minutes vì
-- những giá trị đó không đại diện chính xác cho thời điểm người dùng thao tác.
