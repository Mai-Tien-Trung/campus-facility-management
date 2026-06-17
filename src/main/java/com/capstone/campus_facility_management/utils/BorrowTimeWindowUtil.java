package com.capstone.campus_facility_management.utils;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;

/**
 * Chuẩn hoá thời gian mượn/trả và thời điểm tạo đơn theo độ phân giải <strong>phút</strong>.
 *
 * <ul>
 *   <li>Overlap khung mượn: {@code expectedBorrowDate/ReturnDate} (truncate phút).</li>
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
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    /** Hai thời điểm có cùng bucket phút (dùng cho race {@code createdAt}). */
    public static boolean sameCreationMinute(OffsetDateTime a, OffsetDateTime b) {
        if (a == null || b == null) {
            return false;
        }
        return truncateToMinute(a).equals(truncateToMinute(b));
    }
}
