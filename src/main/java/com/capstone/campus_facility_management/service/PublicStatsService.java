package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.PublicStatsResponse;

public interface PublicStatsService {

    /** Số liệu tổng quan cho trang landing công khai. */
    PublicStatsResponse getPublicStats();
}
