package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.InAppNotificationType;
import com.capstone.campus_facility_management.dto.response.NotificationResponse;
import com.capstone.campus_facility_management.entity.InAppNotification;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository.ExtensionBookingIdView;
import com.capstone.campus_facility_management.repository.InAppNotificationRepository;
import com.capstone.campus_facility_management.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    /** Chỉ cho phép ack type sảnh — không được dùng endpoint này để xóa badge mượn. */
    private static final Set<String> ACKABLE_TYPES = Set.of(
            InAppNotificationType.NEW_VENUE_BOOKING.name(),
            InAppNotificationType.NEW_EXTENSION_REQUEST.name()
    );

    /** Type có {@code refId} = UUID yêu cầu gia hạn — enrich thêm bookingId Integer. */
    private static final Set<String> EXTENSION_BOOKING_REF_TYPES = Set.of(
            InAppNotificationType.NEW_EXTENSION_REQUEST.name(),
            InAppNotificationType.VENUE_EXTENSION_APPROVED.name(),
            InAppNotificationType.VENUE_EXTENSION_REJECTED.name()
    );

    private final InAppNotificationRepository notificationRepository;
    private final BookingExtensionRequestRepository extensionRepository;

    @Override
    @Transactional(readOnly = true)
    public Page<NotificationResponse> getMyNotifications(UUID userId, Pageable pageable) {
        Page<InAppNotification> page =
                notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        Map<UUID, Integer> bookingByExtensionId = loadBookingIds(page.getContent());
        return page.map(n -> {
            // Ưu tiên bookingId lưu trực tiếp trên entity (gia hạn sảnh / vắng mặt)
            if (n.getBookingId() != null) return toResponse(n, n.getBookingId());
            // Fallback: lookup từ extension request (notification cũ chưa có bookingId column)
            return toResponse(n, n.getRefId() != null ? bookingByExtensionId.get(n.getRefId()) : null);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public long getUnreadCount(UUID userId) {
        return notificationRepository.countByUserIdAndReadFalse(userId);
    }

    @Override
    @Transactional
    public void markAsRead(UUID userId, UUID notificationId) {
        InAppNotification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        notification.setRead(true);
    }

    @Override
    @Transactional
    public void markAsUnread(UUID userId, UUID notificationId) {
        // Tìm notification theo id VÀ userId để đảm bảo ownership — user chỉ mark unread được notif của chính mình
        InAppNotification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + notificationId));
        // Set is_read = false (chuyển từ đã đọc sang chưa đọc)
        notification.setRead(false);
    }

    @Override
    @Transactional(readOnly = true)
    public long getUnreadCountByTypes(UUID userId, List<String> types) {
        return notificationRepository.countByUserIdAndReadFalseAndTypeIn(userId, normalizeAckableTypes(types));
    }

    @Override
    @Transactional
    public void markAllAsRead(UUID userId) {
        notificationRepository.markAllReadForUser(userId);
    }

    @Override
    @Transactional
    public int markReadByTypes(UUID userId, List<String> types) {
        return notificationRepository.markReadForUserAndTypes(userId, normalizeAckableTypes(types));
    }

    /** Chuẩn hoá + whitelist type sảnh. Rỗng / type lạ → 400, không đụng bảng. */
    private List<String> normalizeAckableTypes(List<String> types) {
        if (types == null || types.isEmpty()) {
            throw new BadRequestException("Notification types are required");
        }
        List<String> normalized = types.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        if (normalized.isEmpty()) {
            throw new BadRequestException("Notification types are required");
        }
        for (String type : normalized) {
            if (!ACKABLE_TYPES.contains(type)) {
                throw new BadRequestException("Unsupported notification type: " + type);
            }
        }
        return normalized;
    }

    private NotificationResponse toResponse(InAppNotification n, Integer bookingId) {
        return NotificationResponse.builder()
                .id(n.getId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getBody())
                .isRead(n.isRead())
                .referenceId(n.getRefId())
                .bookingId(bookingId)
                .createdAt(n.getCreatedAt())
                .build();
    }

    /** Batch 1 query — tránh N+1 khi trang thông báo có nhiều gia hạn sảnh. */
    private Map<UUID, Integer> loadBookingIds(List<InAppNotification> items) {
        List<UUID> extensionIds = items.stream()
                .filter(n -> n.getRefId() != null && EXTENSION_BOOKING_REF_TYPES.contains(n.getType()))
                .map(InAppNotification::getRefId)
                .distinct()
                .toList();
        if (extensionIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Integer> result = new HashMap<>();
        for (ExtensionBookingIdView row : extensionRepository.findBookingIdsByExtensionIds(extensionIds)) {
            if (row.getId() != null && row.getBookingId() != null) {
                result.put(row.getId(), row.getBookingId());
            }
        }
        return result;
    }
}
