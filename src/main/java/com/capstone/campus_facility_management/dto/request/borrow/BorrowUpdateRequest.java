package com.capstone.campus_facility_management.dto.request.borrow;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

/**
 * Payload để cập nhật đơn mượn đang ở trạng thái PENDING.
 * Tất cả các field đều bắt buộc — thay thế toàn bộ nội dung đơn (full replace).
 * Inherits event purpose, date range, and equipment lines from {@link BorrowRequestPayload}.
 */
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
public class BorrowUpdateRequest extends BorrowRequestPayload {
}
