-- Mở CHECK type cho thông báo in-app đặt sảnh / gia hạn sảnh.
-- Booking.id là Integer nên không nhét vào notifications.ref_id (UUID);
-- gia hạn sảnh có UUID → ref_id = extension.id, ref_type = 'venue_ext'.
-- Đặt sảnh mới: ref_id NULL, ref_type = 'venue'.

ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'new_borrow',
    'approved',
    'rejected',
    'pending_verify',
    'returned',
    'NEW_BORROW_REQUEST',
    'BORROW_RETURNING',
    'BORROW_CANCELLED',
    'STALE_PENDING_REMINDER',
    'BORROW_APPROVED',
    'BORROW_REJECTED',
    'BORROW_HANDOVER',
    'BORROW_NOT_COLLECTED',
    'RETURN_CONFIRMED',
    'PICKUP_REMINDER',
    'BORROW_EXTENSION_APPROVED',
    'BORROW_EXTENSION_REJECTED',
    'EXTENSION_CONFLICT',
    'RETURN_DEADLINE_REMINDER',
    'BORROW_OVERDUE',
    'HANDOVER_REQUESTED',
    'HANDOVER_ACCEPTED',
    'HANDOVER_REJECTED',
    'HANDOVER_SHORTAGE',
    'NEW_VENUE_BOOKING',
    'NEW_EXTENSION_REQUEST'
));

-- ref_type cũ chỉ 10 ký tự ('borrow' / 'extension'); venue_ext cần 9, vẫn vừa.
-- Nới length để phòng type venue dài hơn về sau.
ALTER TABLE notifications ALTER COLUMN ref_type TYPE VARCHAR(20);

ALTER TABLE notifications DROP CONSTRAINT IF EXISTS notifications_ref_type_check;
