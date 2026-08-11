package com.capstone.campus_facility_management.dto.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CancelAuditSessionRequest {

    /**
     * Lý do hủy phiếu kiểm kê đang làm dở.
     * Không bắt buộc, nhưng FE nên cho Admin nhập để dễ truy vết.
     */
    private String reason;
}
