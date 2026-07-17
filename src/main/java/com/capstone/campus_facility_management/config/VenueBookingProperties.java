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
    
    private int operatingStartHour = 6;
    private int operatingEndHour = 18;
    private int bufferTimeMinutes = 15;
    private int timeSlotIncrementMinutes = 15;
    private int maxExtensionHours = 4;
    private int extensionApprovalLeadMinutes = 15;
    private int extensionCheckinGraceMinutes = 10;
    private int maxExtensionsPerBooking = 2;
}
