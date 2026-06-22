package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.WarrantyFilter;
import com.capstone.campus_facility_management.dto.response.WarrantyItemResponse;
import com.capstone.campus_facility_management.dto.response.WarrantySummaryResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface WarrantyService {
    WarrantySummaryResponse getSummary(int expiringWithinDays);

    Page<WarrantyItemResponse> getWarranties(WarrantyFilter filter, Pageable pageable);

    byte[] exportWarranties(WarrantyFilter filter);
}
