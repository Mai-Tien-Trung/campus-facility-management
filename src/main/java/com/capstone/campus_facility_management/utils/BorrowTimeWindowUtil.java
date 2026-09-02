package com.capstone.campus_facility_management.utils;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Chuẩn hoá thời gian mượn/trả và thời điểm tạo đơn theo độ phân giải <strong>phút</strong>.
 *
 * <ul>
 *   <li>Overlap khung mượn: {@code expectedBorrowDate/ReturnDate} (truncate phút).</li>
 *   <li>Occupancy: {@code [borrow, expectedReturn + buffer)} — nửa khoảng.</li>
 *   <li>Race cùng lúc đặt đơn: {@code createdAt} truncate phút — ai tạo trong cùng phút
 *       và trùng khung mượn thì được bypass hard-block, admin xử lý conflict.</li>
 * </ul>
 */
public final class BorrowTimeWindowUtil {

    private BorrowTimeWindowUtil() {
    }

    /** Floor {@code dt} về đầu phút (giây + nano = 0). */
    public static OffsetDateTime truncateToMinute(OffsetDateTime dt) {
        if (dt == null) {
            return null;
        }
        return dt.truncatedTo(ChronoUnit.MINUTES);
    }

    /**
     * {@code expectedReturn + buffer}, truncate phút. {@code null} end hoặc buffer → truncate end (hoặc null).
     */
    public static OffsetDateTime plusBuffer(OffsetDateTime end, Duration buffer) {
        OffsetDateTime truncated = truncateToMinute(end);
        if (truncated == null) {
            return null;
        }
        if (buffer == null || buffer.isZero() || buffer.isNegative()) {
            return truncated;
        }
        return truncateToMinute(truncated.plus(buffer));
    }

    /**
     * Hai khoảng [start, end) có overlap khi so sánh theo phút:
     * {@code startA < endB && startB < endA}
     */
    public static boolean overlapsByMinute(
            OffsetDateTime startA, OffsetDateTime endA,
            OffsetDateTime startB, OffsetDateTime endB) {
        OffsetDateTime aStart = truncateToMinute(startA);
        OffsetDateTime aEnd = truncateToMinute(endA);
        OffsetDateTime bStart = truncateToMinute(startB);
        OffsetDateTime bEnd = truncateToMinute(endB);
        if (aStart == null || aEnd == null || bStart == null || bEnd == null) {
            return false;
        }
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    /**
     * Overlap [start, effectiveEnd) với {@code effectiveEnd = return + buffer}.
     */
    public static boolean overlapsByMinute(
            OffsetDateTime startA, OffsetDateTime endA,
            OffsetDateTime startB, OffsetDateTime endB,
            Duration buffer) {
        return overlapsByMinute(startA, plusBuffer(endA, buffer), startB, plusBuffer(endB, buffer));
    }
}
