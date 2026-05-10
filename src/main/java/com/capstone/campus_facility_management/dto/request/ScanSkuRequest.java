package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ScanSkuRequest {

    /**
     * Mã barcode SKU từ máy quét (VD: "GOO-D5E3-001").
     * Service sẽ tìm AuditSessionItem theo (sessionId, skuCode).
     */
    @NotBlank(message = "skuCode không được để trống")
    private String skuCode;
}
