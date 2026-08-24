package com.capstone.campus_facility_management.dto.request.penalty;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/**
 * Request body for POST /api/v1/admin/penalties/users/{userId}/deduct.
 *
 * <p>Admin can manually deduct a set amount of credibility tokens from a user
 * (e.g., for behavior that doesn't fall under an automated NO_SHOW / NOT_COLLECTED / OVERDUE
 * trigger). The resulting penalty is created with the chosen expiration time
 * and is recoverable via the same restore endpoint as auto-generated penalties.</p>
 *
 * <p>Backend behavior:
 * <ul>
 *   <li>Loads the user, creates a penalty row (venue_booking_penalties or
 *       equipment_borrow_penalties table, depending on {@code type}).</li>
 *   <li>Subtracts the amount from {@code user.credibilityTokens} (clamped to 0).</li>
 *   <li>Triggers blacklist sync — if cumulative tokens-crossed threshold, user gets auto-blacklisted.</li>
 * </ul>
 */
@Getter
@Setter
public class DeductPenaltyRequest {

    /** Số token cần trừ (1..100). BE sẽ clamp về 0 nếu user không đủ. */
    @NotNull(message = "Số token không được để trống")
    @Min(value = 1, message = "Số token phải từ 1 trở lên")
    @Max(value = 100, message = "Số token không được vượt quá 100")
    private Integer tokens;

    /** Lý do penalty — bắt buộc, hiển thị cho user khi họ xem lịch sử. */
    @NotBlank(message = "Lý do không được để trống")
    @Size(max = 500, message = "Lý do không được vượt quá 500 ký tự")
    private String reason;

    /**
     * Loại penalty — chọn bảng lưu trữ:
     * <ul>
     *   <li>{@code VENUE}  → venue_booking_penalties (áp dụng cho vi phạm liên quan đặt sảnh)</li>
     *   <li>{@code BORROW} → equipment_borrow_penalties (áp dụng cho vi phạm liên quan mượn thiết bị)</li>
     * </ul>
     */
    @NotNull(message = "Loại penalty không được để trống")
    private PenaltyType type;

    /**
     * Thời điểm hết hạn (ISO 8601). Phải ở tương lai. BE dùng làm metadata —
     * hiện tại không tự động restore khi hết hạn (policy 2026-07-29), chỉ admin
     * restore thủ công / hoặc tự khôi phục điểm khi được duyệt.
     */
    @NotNull(message = "Thời điểm hết hạn không được để trống")
    private Instant expiresAt;
}
