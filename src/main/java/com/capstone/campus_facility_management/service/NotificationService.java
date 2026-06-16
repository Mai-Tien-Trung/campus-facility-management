package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.NotificationResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface NotificationService {

    Page<NotificationResponse> getMyNotifications(UUID userId, Pageable pageable);

    long getUnreadCount(UUID userId);

    void markAsRead(UUID userId, UUID notificationId);

    void markAsUnread(UUID userId, UUID notificationId);

    void markAllAsRead(UUID userId);
}
