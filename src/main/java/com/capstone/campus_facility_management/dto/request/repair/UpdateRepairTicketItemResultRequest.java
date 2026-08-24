package com.capstone.campus_facility_management.dto.request.repair;

import com.capstone.campus_facility_management.common.enums.RepairItemResult;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateRepairTicketItemResultRequest {

    @NotNull(message = "result là bắt buộc")
    private RepairItemResult result;

    private String repairNote;
}
