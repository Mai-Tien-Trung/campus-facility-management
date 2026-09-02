package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.handover.CreateHandoverRequest;
import com.capstone.campus_facility_management.dto.request.handover.DecideHandoverRequest;
import com.capstone.campus_facility_management.dto.response.handover.AssetHandoverResponse;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;

import java.util.List;
import java.util.UUID;

/**
 * Quản lý yêu cầu bàn giao tài sản giữa hai người mượn trong trường hợp OVERDUE.
 *
 * <p>Flow:
 * <ol>
 *   <li>Borrower A (overdue) tạo handover request sau khi admin cho phép.</li>
 *   <li>Hệ thống thông báo cho borrower B (APPROVED tiếp theo).</li>
 *   <li>B chấp nhận → tài sản chuyển sang đơn B; đơn A hoàn tất.</li>
 *   <li>B từ chối → không thay đổi quyền sở hữu; admin tiếp tục xử lý.</li>
 * </ol>
 */
public interface AssetHandoverService {

    /**
     * Borrower A tạo yêu cầu bàn giao.
     *
     * @param borrowRequestId UUID đơn mượn OVERDUE của A
     * @param requesterId     UUID của A (borrower hiện tại)
     * @param request         payload chứa fromDetailId + (transferQuantity | skuIds)
     */
    AssetHandoverResponse createHandover(UUID borrowRequestId, UUID requesterId,
                                         CreateHandoverRequest request);

    /**
     * Borrower B chấp nhận hoặc từ chối yêu cầu bàn giao.
     *
     * @param handoverId  UUID yêu cầu bàn giao
     * @param requesterId UUID của B (người nhận bàn giao)
     * @param request     {accepted: true/false, rejectReason: ...}
     */
    AssetHandoverResponse decideHandover(UUID handoverId, UUID requesterId,
                                         DecideHandoverRequest request);

    /**
     * Lấy tất cả yêu cầu bàn giao gửi đến borrower B (cần quyết định).
     * Dùng cho trang Notifications / Profile của B.
     */
    List<AssetHandoverResponse> getPendingHandoversForBorrowerB(UUID userId);

    /**
     * Lấy tất cả yêu cầu bàn giao của một đơn OVERDUE (admin / borrower A xem lại).
     */
    List<AssetHandoverResponse> getHandoversForBorrow(UUID borrowRequestId);

    /**
     * Units B reported DAMAGED on an accepted A→B handover that admin has not finalized yet.
     */
    int unfinalizedReportedDamagedQuantity(BorrowRequestDetail fromDetail);

    /**
     * Official DAMAGED processing after admin confirmation. Idempotent.
     *
     * @return number of units finalized this call (0 if already processed)
     */
    int finalizeReportedDamaged(BorrowRequestDetail fromDetail, UUID adminId);
}
