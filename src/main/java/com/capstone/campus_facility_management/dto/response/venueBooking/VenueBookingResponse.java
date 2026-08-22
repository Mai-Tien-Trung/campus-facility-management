package com.capstone.campus_facility_management.dto.response.venueBooking;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckoutType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Response cho mọi endpoint liên quan venue booking.
 *
 * <p>Các field {@code venue*} được enrich từ {@code Venue} entity để FE hiển thị
 * đầy đủ thông tin phòng (tên, vị trí, sức chứa, ảnh, mô tả) mà KHÔNG cần
 * round-trip thêm {@code GET /api/v1/venues/{id}} — tránh N+1 request ở
 * danh sách booking.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VenueBookingResponse {
    private Integer id;
    private Integer venueId;
    private String venueName;
    private String email;
    private Instant startTime;
    private Instant endTime;
    private String eventName;
    private VenueBookingStatus status;
    private VenueCheckInStatus checkInStatus;
    /** Thời điểm người dùng check-in thực tế; null với đơn cũ chưa từng lưu mốc này. */
    private Instant checkedInAt;
    private Instant createdAt;

    // ─── Venue info (enrich từ Venue entity) ──────────────────────────────────
    /** Vị trí phòng (vd: "Tầng 3 - Tòa A1"). Có thể null nếu venue không set. */
    private String venueLocation;
    /** Sức chứa tối đa. Có thể null. */
    private Integer venueCapacity;
    /** Ảnh đầu tiên của venue (dùng làm thumbnail trong danh sách/chi tiết). Có thể null. */
    private String venueImageUrl;
    /** Mô tả ngắn về phòng. Có thể null. */
    private String venueDescription;

    // ─── Check-in/Checkout warnings ─────────────────────────────────────────────
    /** Cờ báo check-in trễ (true nếu check-in sau giờ bắt đầu sự kiện) */
    private Boolean isLateCheckIn;
    /** Số phút check-in trễ (0 nếu đúng giờ hoặc check-in sớm) */
    private Long lateCheckInMinutes;
    /** Cờ báo checkout sớm (true nếu checkout trước giờ kết thúc dự kiến) */
    private Boolean isEarlyCheckout;
    /** Số phút checkout sớm (0 nếu checkout đúng giờ hoặc checkout trễ) */
    private Long earlyCheckoutMinutes;
    /** MANUAL khi người dùng chủ động trả sớm; AUTO khi hệ thống hoàn thành lúc hết giờ. */
    private VenueCheckoutType checkoutType;
    /** Thời điểm hoàn thành theo nghiệp vụ; AUTO luôn dùng endTime. */
    private Instant checkedOutAt;
    /** Ghi chú giải thích cách booking được hoàn thành. */
    private String checkoutNote;
    /** Cảnh báo cho FE hiển thị (nếu có) */
    private String warningMessage;
}
