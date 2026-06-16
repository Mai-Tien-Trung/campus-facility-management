package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.response.NotificationResponse;
import com.capstone.campus_facility_management.entity.InAppNotification;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.InAppNotificationRepository;
import com.capstone.campus_facility_management.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final InAppNotificationRepository notificationRepository;

    @Override
    @Transactional(readOnly = true)
    public Page<NotificationResponse> getMyNotifications(UUID userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(this::toResponse);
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
    @Transactional
    public void markAllAsRead(UUID userId) {
        notificationRepository.markAllReadForUser(userId);
    }

    private NotificationResponse toResponse(InAppNotification n) {
        return NotificationResponse.builder()
                .id(n.getId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getBody())
                .isRead(n.isRead())
                .referenceId(n.getRefId())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
