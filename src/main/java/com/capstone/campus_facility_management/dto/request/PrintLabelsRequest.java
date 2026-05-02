package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class PrintLabelsRequest {

    @NotEmpty(message = "Danh sách SKU không được để trống")
    private List<UUID> skuIds;
}
