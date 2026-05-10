package com.capstone.campus_facility_management.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditSessionDetailResponse {

    private AuditSessionResponse session;

    /**
     * Danh sách items BY_SERIAL — mỗi item là 1 SKU cụ thể.
     * Hiển thị ở nhóm "Thiết bị Serial" trong UI.
     */
    private List<AuditSessionItemResponse> bySerialItems;

    /**
     * Danh sách items BY_QUANTITY — mỗi item là 1 thiết bị.
     * Hiển thị ở nhóm "Thiết bị Số Lượng" trong UI.
     */
    private List<AuditSessionItemResponse> byQuantityItems;
}
