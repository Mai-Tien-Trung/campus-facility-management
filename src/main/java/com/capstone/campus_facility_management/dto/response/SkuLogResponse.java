package com.capstone.campus_facility_management.dto.response;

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

    /**
     * Tên người mượn thiết bị.
     * Lấy qua JOIN: borrow_items → borrow_requests → users.
     * null nếu source không liên quan đến mượn đồ hoặc borrow_requests chưa sẵn sàng.
     */
    private String borrowerName;

    /** Ghi chú tùy chọn */
    private String notes;

    /** Thời điểm xảy ra sự kiện */
    private OffsetDateTime createdAt;
}
