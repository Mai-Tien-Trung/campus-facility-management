package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.borrow.DueSoonBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.NextAffectedBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.OverdueBorrowResponse;
import com.capstone.campus_facility_management.dto.response.handover.WarehouseHandoverEligibilityResponse;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * Quản lý vòng đời "đơn mượn quá hạn trả" (OVERDUE workflow).
 *
 * <ul>
 *   <li>Tự động chuyển BORROWED → OVERDUE khi quá expectedReturnDate.</li>
 *   <li>Gửi reminder nhắc borrower trước hạn trả.</li>
 *   <li>Cung cấp dữ liệu cho trang Admin Overdue.</li>
 * </ul>
 */
public interface BorrowOverdueService {

    /**
     * [Scheduler] Quét đơn BORROWED đã quá hạn trả → chuyển sang OVERDUE.
     * Gửi thông báo cho admin.
     * @return số đơn vừa được chuyển sang OVERDUE
     */
    int markOverdueBorrows();

    /**
     * [Scheduler] Gửi reminder nhắc borrower trước hạn trả.
     * @return số đơn vừa gửi reminder
     */
    int remindApproachingDeadline();

    /**
     * Admin — đơn BORROWED sắp đến hạn trả trong cửa sổ {@code within}.
     */
    List<DueSoonBorrowResponse> getDueSoonBorrows(Duration within);

    /**
     * Admin — số đơn BORROWED sắp đến hạn trả trong cửa sổ {@code within}.
     */
    long countDueSoonBorrows(Duration within);

    /**
     * Admin — lấy danh sách tất cả đơn đang OVERDUE, bao gồm thông tin
     * đơn APPROVED tiếp theo bị ảnh hưởng và khả năng Transfer Asset.
     */
    List<OverdueBorrowResponse> getOverdueBorrows();

    /**
     * Admin — lấy chi tiết một đơn OVERDUE (cùng payload như phần tử trong danh sách).
     */
    OverdueBorrowResponse getOverdueBorrowById(UUID borrowRequestId);

    /**
     * Tìm đơn APPROVED tiếp theo bị ảnh hưởng bởi đơn OVERDUE cho một dòng thiết bị cụ thể.
     * Dùng để hiển thị thông tin borrower B trước khi tạo handover request.
     *
     * @param borrowRequestId  UUID đơn OVERDUE
     * @param detailId         UUID dòng thiết bị trong đơn OVERDUE
     */
    NextAffectedBorrowResponse findNextAffectedBorrow(UUID borrowRequestId, UUID detailId);

    /**
     * Borrower A — phân tích đơn OVERDUE của chính mình: người mượn tiếp theo,
     * số lượng cần bàn giao và trạng thái từng dòng thiết bị.
     */
    OverdueBorrowResponse getOverdueAnalysisForOwner(UUID borrowRequestId, UUID requesterId);

    /**
     * Kiểm tra admin có thể bàn giao từ kho cho đơn APPROVED (khi có đơn OVERDUE ảnh hưởng).
     */
    WarehouseHandoverEligibilityResponse getWarehouseHandoverEligibility(UUID approvedBorrowId);

    /**
     * Ném {@link BadRequestException} nếu không được bàn giao từ kho (kho không đủ, cần A→B).
     */
    void validateWarehouseHandover(UUID approvedBorrowId);

    /**
     * Ném {@link BadRequestException} nếu không được tạo yêu cầu bàn giao A→B (kho còn đủ, v.v.).
     */
    void validateAssetHandoverCreate(UUID overdueBorrowId, UUID fromDetailId);
}
