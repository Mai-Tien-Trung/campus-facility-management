package com.capstone.campus_facility_management.dto.response.handover;

import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Thông tin một đơn mượn đang OVERDUE, dùng cho trang Admin Overdue.
 */
@Data
@Builder
public class OverdueBorrowResponse {

    private UUID borrowRequestId;
    private String eventPurpose;
    private String eventLocation;
    private OffsetDateTime expectedReturnDate;
    private OffsetDateTime overdueAt;

    /** Số phút/giờ đã quá hạn */
    private long overdueMinutes;

    private String borrowerName;
    private String borrowerEmail;
    private String borrowerPhoneNumber;
    private UUID borrowerUserId;

    /** Danh sách thiết bị trong đơn + trạng thái bàn giao của từng thiết bị */
    private List<OverdueEquipmentLine> equipmentLines;

    @Data
    @Builder
    public static class OverdueEquipmentLine {
        private UUID detailId;
        private UUID equipmentId;
        private String equipmentName;
        private String managementType;
        private int requestedQuantity;

        /** Đơn APPROVED tiếp theo bị ảnh hưởng (null nếu không có) */
        private NextAffectedBorrowResponse nextAffectedBorrow;

        /**
         * Transfer Asset có thể hiển thị không (tất cả 9 điều kiện đạt).
         * FE ẩn nút Transfer Asset nếu false.
         */
        private boolean transferAvailable;

        /** Lý do transfer không khả dụng (nếu transferAvailable = false) */
        private String transferUnavailableReason;

        /** Yêu cầu bàn giao đang PENDING (nếu có) */
        private AssetHandoverResponse pendingHandover;
    }
}
