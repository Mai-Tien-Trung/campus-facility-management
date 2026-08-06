package com.capstone.campus_facility_management.dto.request.handover;

import lombok.Data;

/**
 * Request borrower B quyết định chấp nhận / từ chối yêu cầu bàn giao.
 */
@Data
public class DecideHandoverRequest {

    /** true = chấp nhận, false = từ chối */
    private boolean accepted;

    /** Lý do từ chối (bắt buộc khi accepted = false) */
    private String rejectReason;
}
