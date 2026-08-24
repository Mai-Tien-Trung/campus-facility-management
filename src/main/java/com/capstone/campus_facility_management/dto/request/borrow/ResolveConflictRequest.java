package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class ResolveConflictRequest {

    /**
     * Danh sách detailId được DUYỆT. Có thể rỗng khi chỉ từ chối tất cả (không còn tồn).
     */
    private List<UUID> approveDetailIds;

    /**
     * Danh sách detailId của các dòng bị TỪ CHỐI (người thua).
     */
    private List<UUID> disapproveDetailIds;

    /**
     * Lý do quyết định chung — áp cho các dòng bị từ chối và ghi vào audit của xung đột.
     */
    @NotBlank(message = "Lý do quyết định không được để trống.")
    private String rejectNote;

    /**
     * ID xung đột gia hạn ({@code EXTENSION_VS_BORROW}). Null với xung đột đơn-vs-đơn tính động.
     */
    private UUID conflictId;

    /**
     * Với xung đột gia hạn: {@code true} = duyệt gia hạn (từ chối các dòng PENDING thua);
     * {@code false} = từ chối gia hạn (có thể duyệt dòng PENDING thắng). Bỏ qua nếu {@code conflictId} null.
     */
    private Boolean approveExtension;

    /**
     * Nơi lấy thiết bị áp dụng cho mọi dòng được duyệt trong lần resolve này.
     * Bắt buộc khi {@code approveDetailIds} không rỗng. Chỉ text hiển thị — không đụng inventory.
     */
    private String pickupLocation;
}
