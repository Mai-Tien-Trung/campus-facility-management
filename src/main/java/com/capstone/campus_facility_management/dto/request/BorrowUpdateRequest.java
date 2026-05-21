package com.capstone.campus_facility_management.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Payload để cập nhật đơn mượn đang ở trạng thái PENDING.
 * Tất cả các field đều bắt buộc — thay thế toàn bộ nội dung đơn (full replace).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowUpdateRequest {

    @NotBlank(message = "Event purpose is required.")
    private String eventPurpose;

    @NotNull(message = "Expected borrow date is required.")
    private OffsetDateTime expectedBorrowDate;

    @NotNull(message = "Expected return date is required.")
    private OffsetDateTime expectedReturnDate;

    @NotEmpty(message = "At least one equipment line is required.")
    @Valid
    private List<BorrowCreateRequest.BorrowCreateRequestLine> items;
}
