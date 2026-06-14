package com.capstone.campus_facility_management.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
@Builder
public class ImportStockResponse {
    private UUID equipmentId;
    private int importedQuantity;

    /**
     * Danh sách SKU vừa tạo — chỉ có giá trị khi managementType = BY_SERIAL.
     * Luôn trả về list (không bao giờ null), trả [] khi BY_QUANTITY.
     */
    private List<EquipmentSkuResponse> createdSkus;

    private ImportBatchResponse batch;
}
