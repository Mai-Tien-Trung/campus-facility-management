package com.capstone.campus_facility_management.dto.request;

import com.capstone.campus_facility_management.common.enums.SkuStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateSkuStatusRequest {

    @NotNull(message = "status không được để trống")
    private SkuStatus status;

    private String notes;
}
