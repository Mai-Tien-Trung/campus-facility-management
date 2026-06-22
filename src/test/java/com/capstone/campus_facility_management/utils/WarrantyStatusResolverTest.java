package com.capstone.campus_facility_management.utils;

import com.capstone.campus_facility_management.common.enums.WarrantyStatus;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WarrantyStatusResolverTest {

    private final OffsetDateTime now = OffsetDateTime.parse("2026-06-22T10:00:00+07:00");
    private final OffsetDateTime threshold = now.plusDays(30);

    @Test
    void resolvesUnconfiguredWhenExpiryIsNull() {
        assertEquals(WarrantyStatus.UNCONFIGURED,
                WarrantyStatusResolver.resolve(null, now, threshold));
    }

    @Test
    void resolvesExpiredOnlyBeforeNow() {
        assertEquals(WarrantyStatus.EXPIRED,
                WarrantyStatusResolver.resolve(now.minusNanos(1), now, threshold));
    }

    @Test
    void includesNowAndThresholdInExpiringSoon() {
        assertEquals(WarrantyStatus.EXPIRING_SOON,
                WarrantyStatusResolver.resolve(now, now, threshold));
        assertEquals(WarrantyStatus.EXPIRING_SOON,
                WarrantyStatusResolver.resolve(threshold, now, threshold));
    }

    @Test
    void resolvesActiveOnlyAfterThreshold() {
        assertEquals(WarrantyStatus.ACTIVE,
                WarrantyStatusResolver.resolve(threshold.plusNanos(1), now, threshold));
    }
}
