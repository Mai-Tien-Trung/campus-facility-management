package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.venueDashboard.VenueDashboardResponse;

public interface VenueDashboardService {
    
    /**
     * Get venue dashboard statistics for admin overview.
     */
    VenueDashboardResponse getDashboardStatistics();
}
