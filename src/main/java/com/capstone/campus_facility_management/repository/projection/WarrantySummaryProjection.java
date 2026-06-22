package com.capstone.campus_facility_management.repository.projection;

public interface WarrantySummaryProjection {
    long getActive();
    long getExpiringSoon();
    long getExpired();
    long getUnconfigured();
}
