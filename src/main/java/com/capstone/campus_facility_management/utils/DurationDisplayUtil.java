package com.capstone.campus_facility_management.utils;

import java.time.Duration;
import java.time.OffsetDateTime;

/** Hiển thị {@link Duration} bằng tiếng Việt cho email, thông báo và lỗi validation. */
public final class DurationDisplayUtil {

    private DurationDisplayUtil() {
    }

    public static String formatVietnamese(Duration duration) {
        if (duration == null || duration.isZero() || duration.isNegative()) {
            return "0 giây";
        }
        long totalSeconds = duration.getSeconds();
        if (totalSeconds < 60) {
            return totalSeconds + " giây";
        }
        long minutes = duration.toMinutes();
        if (minutes < 60) {
            return minutes + " phút";
        }
        long hours = duration.toHours();
        if (hours < 24) {
            return hours + " giờ";
        }
        return duration.toDays() + " ngày";
    }

    public static String formatRemaining(OffsetDateTime from, OffsetDateTime to) {
        Duration remaining = Duration.between(from, to);
        if (!remaining.isNegative() && remaining.isZero()) {
            return "đã đến hạn";
        }
        if (remaining.isNegative()) {
            return "đã đến hạn";
        }
        return "khoảng " + formatVietnamese(remaining);
    }
}
