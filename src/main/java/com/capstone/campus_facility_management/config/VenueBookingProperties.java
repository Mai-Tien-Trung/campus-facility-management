package com.capstone.campus_facility_management.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "app.booking")
@Getter
@Setter
public class VenueBookingProperties {
    
    private int bufferTimeMinutes = 15;
    /**
     * Time-slot increment (minutes). User-supplied start/end minutes must be
     * a multiple of this value (e.g. 5 → 00, 05, 10, …, 55). Change with
     * care: existing bookings whose minute is not a multiple of the new value
     * will be rejected on next edit.
     */
    private int timeSlotIncrementMinutes = 5;
    private int maxExtensionHours = 4;
    private int extensionApprovalLeadMinutes = 15;
    private int extensionCheckinGraceMinutes = 10;
    private int maxExtensionsPerBooking = 2;

    /** Số phút chờ trước khi auto-approve gia hạn sảnh. 0 = tắt tính năng. */
    private int extensionAutoApproveMinutes = 5;
}
