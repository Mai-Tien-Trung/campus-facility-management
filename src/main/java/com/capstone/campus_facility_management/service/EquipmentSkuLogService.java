package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.response.SkuLogResponse;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;

import java.util.List;
import java.util.UUID;

public interface EquipmentSkuLogService {

    /**
     * Ghi 1 entry vào equipment_sku_logs.
     * Chạy trong transaction cha (REQUIRED) — commit cùng lúc với SKU,
     * đảm bảo FK constraint equipment_sku_logs.sku_id luôn thỏa mãn.
     *
     * Nhận thẳng entity EquipmentSku thay vì UUID — tránh query DB thừa.
     *
     * @param sku       Entity SKU từ tx cha — đã có id, skuCode sẵn
     * @param from      Trạng thái trước — null khi mới tạo (STOCK_IMPORT)
     * @param to        Trạng thái sau
     * @param changedBy UUID Admin thực hiện — null với BORROW_* (hệ thống tự động)
     * @param source    Nguồn gốc thay đổi
     * @param notes     Ghi chú tùy chọn
     */
    void logStatusChange(EquipmentSku sku,
                         SkuStatus from,
                         SkuStatus to,
                         UUID changedBy,
                         SkuLogSource source,
                         String notes);

    /**
     * API #25 — Lịch sử trạng thái của 1 SKU cụ thể.
     * Sắp xếp mới nhất lên trước.
     *
     * @throws ResourceNotFoundException nếu SKU không tồn tại
     */
    List<SkuLogResponse> getLogsBySku(UUID skuId);

    /**
     * API #26 — Toàn bộ lịch sử SKU của 1 thiết bị (tất cả mã serial).
     * Sắp xếp mới nhất lên trước.
     *
     * @throws ResourceNotFoundException nếu thiết bị không tồn tại
     */
    List<SkuLogResponse> getLogsByEquipment(UUID equipmentId);

    /**
     * E3 — Export toàn bộ lịch sử trạng thái SKU của 1 thiết bị ra CSV.
     */
    byte[] exportEquipmentSkuLogsCsv(UUID equipmentId);

    /**
     * E4 — Export lịch sử trạng thái của 1 SKU cụ thể ra CSV.
     */
    byte[] exportSkuLogsCsv(UUID skuId);
}