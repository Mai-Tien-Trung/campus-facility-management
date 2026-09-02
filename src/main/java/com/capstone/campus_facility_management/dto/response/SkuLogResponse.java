package com.capstone.campus_facility_management.dto.response;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ItemCondition;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Builder
public class SkuLogResponse {

    private UUID id;

    /** ID của SKU */
    private UUID skuId;

    /** Mã SKU — VD: TV-A3F2-001 */
    private String skuCode;

    /**
     * Trạng thái trước khi thay đổi.
     * null khi SKU mới nhập kho lần đầu (source = STOCK_IMPORT).
     */
    private SkuStatus fromStatus;

    /** Trạng thái sau khi thay đổi */
    private SkuStatus toStatus;

    /** Nguồn gốc thay đổi */
    private SkuLogSource source;

    /**
     * Tên Admin thực hiện hành động.
     * null với BORROW_* (hệ thống tự động).
     */
    private String changedByName;

    /** Email người thực hiện — null khi hệ thống tự ghi hoặc không resolve được user. */
    private String changedByEmail;

    /**
     * Tên người mượn thiết bị.
     * Lấy qua JOIN: borrow_items → borrow_requests → users.
     * null nếu source không liên quan đến mượn đồ hoặc borrow_requests chưa sẵn sàng.
     */
    private String borrowerName;

    /** Email người mượn — null khi không resolve được đơn mượn. */
    private String borrowerEmail;

    /** ID đơn mượn liên quan — dùng deep-link admin history. */
    private UUID borrowRequestId;

    /**
     * Bên A trong bàn giao A→B (đơn nguồn). Với sự kiện mượn thường, trùng borrowRequestId.
     */
    private UUID fromBorrowRequestId;
    private String fromBorrowerName;
    private String fromBorrowerEmail;

    /**
     * Bên B trong bàn giao A→B (đơn đích). null nếu sự kiện không phải chuyển đơn.
     */
    private UUID toBorrowRequestId;
    private String toBorrowerName;
    private String toBorrowerEmail;

    /** Trạng thái hiện tại của đơn mượn (snapshot tại thời điểm đọc API). */
    private BorrowStatus borrowRequestStatus;

    /** Mục đích sự kiện trên đơn mượn. */
    private String borrowEventPurpose;

    /**
     * Tình trạng trả (admin xác nhận hoặc người mượn báo cáo) — chỉ có trên sự kiện trả.
     */
    private ItemCondition returnCondition;

    /**
     * Admin xác nhận trả thiết bị — mapped từ changedByName khi source là BORROW_RETURN/BORROW_DAMAGED.
     * null nếu hệ thống tự ghi hoặc chưa có admin xác nhận.
     */
    private String returnConfirmedByName;

    /** Ghi chú tùy chọn */
    private String notes;

    /** Thời điểm xảy ra sự kiện */
    private OffsetDateTime createdAt;

    /**
     * true khi dòng được suy ra từ borrow_items (không có bản ghi equipment_sku_logs tương ứng).
     * Dùng để hiển thị lịch sử mượn/trả cho dữ liệu cũ.
     */
    private boolean derivedFromBorrowRecord;
}
