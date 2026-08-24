package com.capstone.campus_facility_management.service.implement.repair;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.dto.response.repair.EligibleRepairItemResponse;
import com.capstone.campus_facility_management.mapper.RepairTicketMapper;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SerialRepairEligibleItemQueryStrategy implements RepairEligibleItemQueryStrategy {

    private final EquipmentSkuRepository equipmentSkuRepository;
    private final RepairTicketMapper repairTicketMapper;

    @Override
    public ManagementType supports() {
        return ManagementType.BY_SERIAL;
    }

    @Override
    public Page<EligibleRepairItemResponse> findEligible(String keyword, Pageable pageable) {
        return equipmentSkuRepository.findEligibleDamagedForRepair(keyword, pageable)
                .map(repairTicketMapper::toEligibleSerialResponse);
    }
}
