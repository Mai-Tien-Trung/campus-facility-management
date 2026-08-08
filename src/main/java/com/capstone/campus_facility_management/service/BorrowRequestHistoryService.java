package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowRequestHistoryAction;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowRequestHistoryResponse;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Ghi nhận và truy vấn lịch sử vòng đời đơn mượn.
 * Tách biệt với {@link BorrowerIncidentService}.
 */
public interface BorrowRequestHistoryService {

    /**
     * Ghi một bản ghi lịch sử.
     *
     * @param request     đơn mượn
     * @param action      loại hành động
     * @param fromStatus  trạng thái trước (nullable)
     * @param toStatus    trạng thái sau (nullable)
     * @param actorId     người thực hiện; null = dùng SecurityContext hoặc hệ thống
     * @param description ghi chú / lý do
     */
    void record(BorrowRequest request,
                BorrowRequestHistoryAction action,
                BorrowStatus fromStatus,
                BorrowStatus toStatus,
                UUID actorId,
                String description);

    /**
     * Timeline lịch sử của một đơn — mới nhất trước.
     */
    Page<BorrowRequestHistoryResponse> getHistory(UUID borrowRequestId, Pageable pageable);
}
