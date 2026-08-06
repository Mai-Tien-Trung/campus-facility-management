package com.capstone.campus_facility_management.dto.request;

import lombok.Getter;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
public class CompleteAuditSessionRequest {

    /**
     * Danh sách mã tem thiếu đã được Admin xác nhận là mất.
     * Có thể gửi mã tem đầy đủ hoặc labelNo nếu labelNo không bị trùng trong danh sách MISSING.
     */
    private List<String> confirmedLostLabels;

    /**
     * Danh sách mã SKU thiếu đã được Admin xác nhận là mất.
     * Chỉ áp dụng cho item BY_SERIAL có scan result MISSING trong phiếu.
     */
    private List<String> confirmedLostSkuCodes;

    /** Ghi chú chốt kiểm kê, sẽ được append vào notes của phiếu. */
    private String notes;
}
