package com.capstone.campus_facility_management.dto.response.venueDashboard;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VenueDashboardResponse {
    
    private long totalVenues;
    private long activeVenues;
    private long maintenanceVenues;
    
    private long totalBookings;
    private long confirmedBookings;
    private long completedBookings;
    private long cancelledBookings;
    private long noShowBookings;
    
    private long bookingsToday;
    private long bookingsThisWeek;
    private long bookingsThisMonth;
    
    private double averageBookingsPerDay;
    private double utilizationRate;
}
