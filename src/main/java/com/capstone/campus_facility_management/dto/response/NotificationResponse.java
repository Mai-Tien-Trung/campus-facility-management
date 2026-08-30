package com.capstone.campus_facility_management.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponse {

    private UUID id;
    private String type;
    private String title;
    private String message;
    /**
     * Trạng thái đã đọc.
     *
     * Lưu ý: Lombok @Getter trên `boolean isRead` sinh ra getter tên `isRead()`.
     * Jackson bean introspection mặc định strip prefix `is` → property name = `read`
     * → JSON key là `"read"`, KHÔNG PHẢI `"isRead"`. Điều này gây mismatch với FE
     * (FE đọc `n.isRead` → undefined → tất cả notification hiển thị "Mới" mãi mãi
     * dù BE đã mark read thành công).
     *
     * Dùng {@code @JsonProperty("isRead")} để force serialize thành key `isRead`,
     * khớp với interface Notification bên FE.
     */
    @JsonProperty("isRead")
    private boolean isRead;
    private UUID referenceId;
    /**
     * Id đặt sảnh (Integer) — không nhét được vào {@code referenceId} (UUID).
     * Có với thông báo gia hạn sảnh để FE nhảy thẳng {@code /user/bookings/{bookingId}}.
     */
    private Integer bookingId;
    private OffsetDateTime createdAt;
}
