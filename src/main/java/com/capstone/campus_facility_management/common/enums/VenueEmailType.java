package com.capstone.campus_facility_management.common.enums;

/**
 * Loại email gửi trong workflow đặt phòng (venue booking).
 *
 * <p>Mỗi enum gắn với một template Thymeleaf trong
 * {@code src/main/resources/templates/} và một subject hiển thị trên hộp thư.</p>
 */
public enum VenueEmailType {

    // ── User recipients ───────────────────────────────────────────────────────

    /**
     * U1 — Đặt phòng tự động xác nhận thành công (tạo mới → CONFIRMED).
     * Gửi ngay cho người đặt sau khi booking được tạo.
     */
    USER_BOOKING_CONFIRMED(
            "venue-user-booking-confirmed",
            "[Campus FM] Xác nhận đặt phòng thành công",
            Audience.USER),

    // ── Admin recipients ─────────────────────────────────────────────────────

    /**
     * A1 — Có đặt phòng mới được tạo (phòng nào, ai đặt, giờ nào).
     * Gửi tới toàn bộ admin đang active.
     */
    ADMIN_NEW_BOOKING(
            "venue-admin-new-booking",
            "[Campus FM] Đặt phòng mới — chờ theo dõi",
            Audience.ADMIN);

    private final String templateName;
    private final String subject;
    private final Audience audience;

    VenueEmailType(String templateName, String subject, Audience audience) {
        this.templateName = templateName;
        this.subject = subject;
        this.audience = audience;
    }

    public String getTemplateName() {
        return templateName;
    }

    public String getSubject() {
        return subject;
    }

    public Audience getAudience() {
        return audience;
    }

    public boolean isAdminEmail() {
        return audience == Audience.ADMIN;
    }

    public enum Audience {
        ADMIN, USER
    }
}
