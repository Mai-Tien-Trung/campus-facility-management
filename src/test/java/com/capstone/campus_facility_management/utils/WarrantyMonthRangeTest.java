package com.capstone.campus_facility_management.utils;

import com.capstone.campus_facility_management.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import java.time.YearMonth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class WarrantyMonthRangeTest {

    @Test
    void expandsMonthsToInclusiveVietnamDateRange() {
        WarrantyMonthRange range = WarrantyMonthRange.of(
                YearMonth.of(2026, 6), YearMonth.of(2026, 8));

        assertEquals("2026-06-01T00:00+07:00", range.from().toString());
        assertEquals("2026-08-31T23:59:59.999999999+07:00", range.to().toString());
    }

    @Test
    void allowsOpenEndedRange() {
        WarrantyMonthRange range = WarrantyMonthRange.of(null, YearMonth.of(2026, 8));

        assertNull(range.from());
        assertEquals("2026-08-31T23:59:59.999999999+07:00", range.to().toString());
    }

    @Test
    void rejectsReversedRange() {
        assertThrows(BadRequestException.class, () -> WarrantyMonthRange.of(
                YearMonth.of(2026, 9), YearMonth.of(2026, 8)));
    }
}
