package com.capstone.campus_facility_management.service.implement.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.response.repair.EligibleRepairItemResponse;
import com.capstone.campus_facility_management.mapper.RepairTicketMapper;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class QuantityRepairEligibleItemQueryStrategy implements RepairEligibleItemQueryStrategy {

    private final EquipmentRepository equipmentRepository;
    private final RepairTicketMapper repairTicketMapper;

    @Override
    public ManagementType supports() {
        return ManagementType.BY_QUANTITY;
    }

    @Override
    public Page<EligibleRepairItemResponse> findEligible(String keyword, Pageable pageable) {
        return equipmentRepository.findEligibleQuantityForRepair(keyword, pageable)
                .map(repairTicketMapper::toEligibleQuantityResponse);
    }
}
