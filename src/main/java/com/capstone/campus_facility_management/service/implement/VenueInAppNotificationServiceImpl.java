package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.InAppNotificationType;
import com.capstone.campus_facility_management.dto.response.NotificationResponse;
import com.capstone.campus_facility_management.entity.BookingExtensionRequest;
import com.capstone.campus_facility_management.entity.InAppNotification;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.repository.InAppNotificationRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.SseNotificationService;
import com.capstone.campus_facility_management.service.VenueInAppNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/**
 * Persist hàng thông báo + đẩy SSE cho admin khi có đặt sảnh / gia hạn mới.
 *
 * {@code VenueBooking.id} là Integer — không nhét vào {@code refId} (UUID).
 * Đặt sảnh: {@code refId = null}, {@code refType = venue}.
 * Gia hạn: {@code refId = extension.id} (UUID), {@code refType = venue_ext}.
 * FE admin dùng {@code appendRef: false} nên không cần id trên URL.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class VenueInAppNotificationServiceImpl implements VenueInAppNotificationService {

    private static final String REF_TYPE_VENUE = "venue";
    private static final String REF_TYPE_VENUE_EXT = "venue_ext";
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

    private final InAppNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final SseNotificationService sseNotificationService;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyAdminsNewBooking(VenueBooking booking) {
        InAppNotificationType type = InAppNotificationType.NEW_VENUE_BOOKING;
        String body = buildNewBookingBody(booking);
        for (User admin : userRepository.findActiveAdmins()) {
            persistAndPush(admin.getId(), type, type.getDefaultTitle(), body, null, REF_TYPE_VENUE, booking.getId());
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyAdminsNewExtension(BookingExtensionRequest extension) {
        InAppNotificationType type = InAppNotificationType.NEW_EXTENSION_REQUEST;
        String body = buildNewExtensionBody(extension);
        UUID refId = extension.getId();
        for (User admin : userRepository.findActiveAdmins()) {
            persistAndPush(admin.getId(), type, type.getDefaultTitle(), body, refId, REF_TYPE_VENUE_EXT,
                    resolveBookingId(extension));
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyRequesterExtensionDecision(BookingExtensionRequest extension, boolean approved) {
        User requester = resolveRequester(extension);
        if (requester == null || requester.getId() == null) {
            log.warn("[InApp] skip extension decision notify — requester missing, extension={}",
                    extension != null ? extension.getId() : null);
            return;
        }
        InAppNotificationType type = approved
                ? InAppNotificationType.VENUE_EXTENSION_APPROVED
                : InAppNotificationType.VENUE_EXTENSION_REJECTED;
        persistAndPush(
                requester.getId(),
                type,
                type.getDefaultTitle(),
                buildExtensionDecisionBody(extension, approved),
                extension.getId(),
                REF_TYPE_VENUE_EXT,
                resolveBookingId(extension));
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyRequesterNoShow(VenueBooking booking) {
        if (booking == null || booking.getUser() == null || booking.getUser().getId() == null) {
            log.warn("[InApp] skip no-show notify — booking or user missing");
            return;
        }
        InAppNotificationType type = InAppNotificationType.VENUE_NO_SHOW;
        persistAndPush(
                booking.getUser().getId(),
                type,
                type.getDefaultTitle(),
                buildNoShowBody(booking),
                null,
                REF_TYPE_VENUE,
                booking.getId());
    }

    private void persistAndPush(UUID userId, InAppNotificationType type, String title,
                                String body, UUID refId, String refType, Integer bookingId) {
        InAppNotification saved = notificationRepository.save(InAppNotification.builder()
                .userId(userId)
                .type(type.name())
                .title(title)
                .body(body)
                .refId(refId)
                .refType(refType)
                .bookingId(bookingId)
                .read(false)
                .build());

        NotificationResponse sseData = NotificationResponse.builder()
                .id(saved.getId())
                .type(saved.getType())
                .title(saved.getTitle())
                .message(saved.getBody())
                .isRead(false)
                .referenceId(saved.getRefId())
                .bookingId(bookingId)
                .createdAt(saved.getCreatedAt())
                .build();

        sseNotificationService.sendToUser(userId, type.name(), sseData);
        log.debug("[InApp] {} persisted + SSE for user {}", type, userId);
    }

    private String buildNewBookingBody(VenueBooking booking) {
        String venueName = resolveVenueName(booking);
        String event = booking.getEventName() != null && !booking.getEventName().isBlank()
                ? booking.getEventName() : "Sự kiện";
        String who = resolveUserLabel(booking.getUser());
        return who + " vừa đặt \"" + venueName + "\" cho \"" + event + "\" · "
                + formatInstant(booking.getStartTime()) + " – " + formatInstant(booking.getEndTime()) + ".";
    }

    private String buildNewExtensionBody(BookingExtensionRequest extension) {
        VenueBooking booking = extension.getBooking();
        String venueName = resolveVenueName(booking);
        String who = resolveUserLabel(extension.getUser() != null ? extension.getUser()
                : (booking != null ? booking.getUser() : null));
        String newEnd = extension.getNewEndTime() != null
                ? DATE_TIME_FORMATTER.format(extension.getNewEndTime().atZoneSameInstant(VN_ZONE))
                : "";
        return who + " yêu cầu gia hạn sảnh \"" + venueName + "\" đến " + newEnd + ".";
    }

    private String buildExtensionDecisionBody(BookingExtensionRequest extension, boolean approved) {
        VenueBooking booking = extension.getBooking();
        String venueName = resolveVenueName(booking);
        String newEnd = formatNewEnd(extension);
        if (approved) {
            return "Yêu cầu gia hạn sảnh \"" + venueName + "\" đã được duyệt"
                    + (newEnd.isEmpty() ? "." : ". Thời gian kết thúc mới: " + newEnd + ".");
        }
        String note = extension.getAdminNote();
        String reason = (note != null && !note.isBlank()) ? " Lý do: " + note.trim() : "";
        return "Yêu cầu gia hạn sảnh \"" + venueName + "\" đã bị từ chối." + reason;
    }

    private String buildNoShowBody(VenueBooking booking) {
        String venueName = resolveVenueName(booking);
        String event = booking.getEventName() != null && !booking.getEventName().isBlank()
                ? " (" + booking.getEventName() + ")" : "";
        String time = formatInstant(booking.getStartTime());
        return "Lịch đặt sảnh \"" + venueName + "\"" + event
                + (time.isEmpty() ? "" : " lúc " + time)
                + " đã bị đánh dấu vắng mặt. Bạn đã bị trừ 10 điểm uy tín.";
    }

    private Integer resolveBookingId(BookingExtensionRequest extension) {
        if (extension == null || extension.getBooking() == null) return null;
        return extension.getBooking().getId();
    }

    private User resolveRequester(BookingExtensionRequest extension) {
        if (extension == null) return null;
        if (extension.getUser() != null) return extension.getUser();
        VenueBooking booking = extension.getBooking();
        return booking != null ? booking.getUser() : null;
    }

    private String formatNewEnd(BookingExtensionRequest extension) {
        if (extension.getNewEndTime() != null) {
            return DATE_TIME_FORMATTER.format(extension.getNewEndTime().atZoneSameInstant(VN_ZONE));
        }
        return "";
    }

    private String resolveVenueName(VenueBooking booking) {
        if (booking == null) return "sảnh";
        Venue venue = booking.getVenue();
        if (venue != null && venue.getName() != null && !venue.getName().isBlank()) {
            return venue.getName();
        }
        return "sảnh";
    }

    private String resolveUserLabel(User user) {
        if (user == null) return "Giảng viên";
        if (user.getFullName() != null && !user.getFullName().isBlank()) return user.getFullName();
        if (user.getEmail() != null && !user.getEmail().isBlank()) return user.getEmail();
        return "Giảng viên";
    }

    private String formatInstant(java.time.Instant instant) {
        if (instant == null) return "";
        return DATE_TIME_FORMATTER.format(instant.atZone(VN_ZONE));
    }
}
