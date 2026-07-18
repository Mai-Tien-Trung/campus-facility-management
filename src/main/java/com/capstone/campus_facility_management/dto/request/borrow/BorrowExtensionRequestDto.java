package com.capstone.campus_facility_management.dto.request.borrow;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Payload user gửi để yêu cầu gia hạn đơn mượn.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BorrowExtensionRequestDto {

    @NotNull(message = "Ngày trả mới không được để trống.")
    private OffsetDateTime newReturnDate;

    @Size(max = 500, message = "Lý do không được vượt quá 500 ký tự.")
    private String reason;
}
