package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.common.ApiResponse;
import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.dto.request.MarkNotificationsReadByTypesRequest;
import com.capstone.campus_facility_management.dto.response.NotificationResponse;
import com.capstone.campus_facility_management.service.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping("/my")
    public ResponseEntity<ApiResponse<Page<NotificationResponse>>> getMyNotifications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest request) {
        UUID userId = requireUserId(request);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<NotificationResponse> result = notificationService.getMyNotifications(userId, pageable);
        return ResponseEntity.ok(ApiResponse.ok(result, "Notifications retrieved successfully."));
    }

    @GetMapping("/my/unread-count")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCount(HttpServletRequest request) {
        UUID userId = requireUserId(request);
        long count = notificationService.getUnreadCount(userId);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("count", count), "Unread count retrieved successfully."));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<ApiResponse<Void>> markAsRead(
            @PathVariable UUID id,
            HttpServletRequest request) {
        UUID userId = requireUserId(request);
        notificationService.markAsRead(userId, id);
        return ResponseEntity.ok(ApiResponse.ok("Notification marked as read."));
    }

    @PatchMapping("/{id}/unread")
    public ResponseEntity<ApiResponse<Void>> markAsUnread(
            @PathVariable UUID id,
            HttpServletRequest request) {
        UUID userId = requireUserId(request);
        // Đánh dấu notification là chưa đọc (set is_read = false)
        notificationService.markAsUnread(userId, id);
        return ResponseEntity.ok(ApiResponse.ok("Notification marked as unread."));
    }

    @GetMapping("/my/unread-count-by-types")
    public ResponseEntity<ApiResponse<Map<String, Long>>> getUnreadCountByTypes(
            @RequestParam List<String> types,
            HttpServletRequest request) {
        UUID userId = requireUserId(request);
        long count = notificationService.getUnreadCountByTypes(userId, types);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("count", count), "Unread count by types retrieved successfully."));
    }

    @PatchMapping("/my/read-all")
    public ResponseEntity<ApiResponse<Void>> markAllAsRead(HttpServletRequest request) {
        UUID userId = requireUserId(request);
        notificationService.markAllAsRead(userId);
        return ResponseEntity.ok(ApiResponse.ok("All notifications marked as read."));
    }

    /** Đánh dấu đã đọc theo type — chỉ NEW_VENUE_BOOKING / NEW_EXTENSION_REQUEST. */
    @PatchMapping("/my/read-by-types")
    public ResponseEntity<ApiResponse<Map<String, Integer>>> markReadByTypes(
            @Valid @RequestBody MarkNotificationsReadByTypesRequest body,
            HttpServletRequest request) {
        UUID userId = requireUserId(request);
        int updated = notificationService.markReadByTypes(userId, body.getTypes());
        return ResponseEntity.ok(ApiResponse.ok(Map.of("updated", updated), "Notifications marked as read by types."));
    }

    private static UUID requireUserId(HttpServletRequest request) {
        UUID userId = (UUID) request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User ID not found in token.");
        }
        return userId;
    }
}
