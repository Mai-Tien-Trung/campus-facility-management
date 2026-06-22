package com.capstone.campus_facility_management.utils;

import com.capstone.campus_facility_management.common.enums.WarrantyStatus;

import java.time.OffsetDateTime;

public final class WarrantyStatusResolver {

    private WarrantyStatusResolver() {
    }

    public static WarrantyStatus resolve(
            OffsetDateTime warrantyExpiresAt,
            OffsetDateTime now,
            OffsetDateTime warningThreshold) {
        if (warrantyExpiresAt == null) {
            return WarrantyStatus.UNCONFIGURED;
        }
        if (warrantyExpiresAt.isBefore(now)) {
            return WarrantyStatus.EXPIRED;
        }
        if (!warrantyExpiresAt.isAfter(warningThreshold)) {
            return WarrantyStatus.EXPIRING_SOON;
        }
        return WarrantyStatus.ACTIVE;
    }
}
