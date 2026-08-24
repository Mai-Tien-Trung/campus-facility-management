package com.capstone.campus_facility_management.service.implement.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.response.repair.EligibleRepairItemResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Strategy for querying picker items that differ between BY_SERIAL and BY_QUANTITY.
 */
public interface RepairEligibleItemQueryStrategy {

    ManagementType supports();

    Page<EligibleRepairItemResponse> findEligible(String keyword, Pageable pageable);
}
