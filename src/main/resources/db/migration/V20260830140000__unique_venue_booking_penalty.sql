-- Chặn 2 row no-show ĐANG hiệu lực cùng một booking (race 2 instance BE).
-- Partial: chỉ unrestored. Booking 17/28 trên Neon có 2 row đã restore — unique full sẽ fail.
-- Admin trừ tay để venue_booking_id NULL nên không dính index.
-- Java existsByVenueBooking_Id vẫn chặn phạt lại cả khi row cũ đã restore.

CREATE UNIQUE INDEX IF NOT EXISTS uq_venue_booking_penalties_booking
    ON venue_booking_penalties (venue_booking_id)
    WHERE venue_booking_id IS NOT NULL AND is_restored = FALSE;

-- Dọn điểm vượt trần do restore không cap (huy@fe.edu.vn = 110, 30/08/2026).
UPDATE users SET credibility_tokens = 100 WHERE credibility_tokens > 100;
