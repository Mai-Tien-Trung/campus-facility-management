package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.util.UUID;

/**
 * Payload for admin urgent borrow request creation.
 * Admin chọn người mượn từ hệ thống; đơn bỏ qua DRAFT/PENDING/APPROVED
 * và được tạo trực tiếp ở trạng thái BORROWED với tất cả dòng đã xác nhận.
 */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
public class UrgentBorrowRequest extends BorrowRequestPayload {

    @NotNull(message = "Requester is required.")
    private UUID requesterId;

    /** Ghi chú tuỳ chọn của admin về lý do mượn khẩn cấp. */
    private String adminNote;
}
