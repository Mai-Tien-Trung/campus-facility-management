package com.capstone.campus_facility_management.utils;

import com.capstone.campus_facility_management.exception.BadRequestException;

import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;

/** Converts optional month/year filters into an inclusive warranty date range. */
public record WarrantyMonthRange(OffsetDateTime from, OffsetDateTime to) {

    private static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    public static WarrantyMonthRange of(YearMonth fromMonth, YearMonth toMonth) {
        if (fromMonth != null && toMonth != null && fromMonth.isAfter(toMonth)) {
            throw new BadRequestException("warrantyFrom must not be after warrantyTo.");
        }

        OffsetDateTime from = fromMonth == null
                ? null
                : fromMonth.atDay(1).atStartOfDay(VIETNAM_ZONE).toOffsetDateTime();
        OffsetDateTime to = toMonth == null
                ? null
                : toMonth.plusMonths(1).atDay(1).atStartOfDay(VIETNAM_ZONE)
                        .minusNanos(1)
                        .toOffsetDateTime();

        return new WarrantyMonthRange(from, to);
    }
}
