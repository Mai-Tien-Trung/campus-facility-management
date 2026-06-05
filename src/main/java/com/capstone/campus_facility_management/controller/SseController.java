package com.capstone.campus_facility_management.controller;

import com.capstone.campus_facility_management.config.JwtAuthFilter;
import com.capstone.campus_facility_management.service.SseNotificationService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.UUID;

/**
 * Endpoint SSE cho real-time notifications.
 *
 * Client (user/admin) kết nối GET /api/v1/notifications/stream và giữ
 * kết nối mở. Server push events qua SseNotificationService.
 *
 * Auth: JWT qua HttpOnly cookie accessToken (browser tự gửi) hoặc
 *       Authorization: Bearer header.
 */
@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
public class SseController {

    private final SseNotificationService sseNotificationService;

    /**
     * SSE stream — kết nối và nhận real-time notifications.
     * Yêu cầu: JWT token hợp lệ trong cookie hoặc Authorization header.
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(HttpServletRequest request) {
        UUID userId = (UUID) request.getAttribute(JwtAuthFilter.JWT_USER_ID_ATTRIBUTE);
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User ID not found in token.");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean isAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        return sseNotificationService.subscribe(userId, isAdmin);
    }
}
