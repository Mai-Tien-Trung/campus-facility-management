package com.capstone.campus_facility_management.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Quản lý SSE emitters cho toàn bộ users và admins đang kết nối.
 *
 * Thread-safety:
 *  - ConcurrentHashMap cho userId → list mapping (concurrent reads/writes)
 *  - CopyOnWriteArrayList cho mỗi user's list (concurrent iteration + removal)
 *  - Tất cả send operation bắt dead emitters và dọn dẹp ngay
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class SseNotificationService {

    private final ObjectMapper objectMapper;

    /** userId → danh sách emitters (hỗ trợ nhiều tab trên cùng trình duyệt) */
    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> userEmitters
            = new ConcurrentHashMap<>();

    /** Tập hợp userId của admin đang kết nối — dùng cho sendToAllAdmins */
    private final ConcurrentHashMap<UUID, Boolean> adminUserIds = new ConcurrentHashMap<>();

    // ─────────────────────────────────────────────────────────────────────────
    // Subscribe / Unsubscribe
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Đăng ký SSE emitter mới cho userId.
     *
     * @param userId  UUID của user (lấy từ JWT)
     * @param isAdmin true nếu user có ROLE_ADMIN
     * @return SseEmitter — trả về cho Spring để stream response
     */
    public SseEmitter subscribe(UUID userId, boolean isAdmin) {
        // 0L = không timeout — kết nối tồn tại đến khi client đóng hoặc lỗi mạng
        SseEmitter emitter = new SseEmitter(0L);

        // Đăng ký vào map (hỗ trợ multi-tab)
        userEmitters.computeIfAbsent(userId, k -> new CopyOnWriteArrayList<>()).add(emitter);
        if (isAdmin) adminUserIds.put(userId, true);

        // Callback dọn dẹp khi kết nối đóng (completion / timeout / error)
        Runnable cleanup = () -> removeEmitter(userId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(cleanup);
        emitter.onError(e -> cleanup.run());

        // Gửi CONNECTED event để FE biết stream đã sẵn sàng
        try {
            emitter.send(SseEmitter.event()
                    .name("CONNECTED")
                    .data("{\"connected\":true}")
                    .id("0"));
        } catch (IOException e) {
            removeEmitter(userId, emitter);
        }

        log.info("[SSE] Subscribed: userId={}, isAdmin={}, totalConnected={}", userId, isAdmin, userEmitters.size());
        return emitter;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Send
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Gửi SSE event tới một user cụ thể (tất cả tab của họ).
     * Emitter nào gặp IOException sẽ bị dọn dẹp ngay.
     */
    public void sendToUser(UUID userId, String eventType, Object payload) {
        CopyOnWriteArrayList<SseEmitter> emitters = userEmitters.get(userId);
        if (emitters == null || emitters.isEmpty()) return;

        String jsonData = toJson(payload);
        List<SseEmitter> dead = new ArrayList<>();

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(SseEmitter.event()
                        .name(eventType)
                        .data(jsonData)
                        .id(String.valueOf(System.currentTimeMillis())));
            } catch (IOException e) {
                dead.add(emitter);
            }
        }

        emitters.removeAll(dead);
        log.debug("[SSE] Sent '{}' to userId={}, deadRemoved={}", eventType, userId, dead.size());
    }

    /**
     * Broadcast event tới tất cả admin đang kết nối.
     * Dùng khi user tạo đơn mới (NEW_BORROW_REQUEST) hoặc nộp trả (BORROW_RETURNING).
     */
    public void sendToAllAdmins(String eventType, Object payload) {
        if (adminUserIds.isEmpty()) return;
        log.debug("[SSE] Broadcasting '{}' to {} admins", eventType, adminUserIds.size());
        adminUserIds.keySet().forEach(adminId -> sendToUser(adminId, eventType, payload));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Heartbeat
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Gửi heartbeat mỗi 25 giây để:
     *  1. Giữ kết nối khỏi bị proxy/load balancer timeout
     *  2. Phát hiện và dọn dẹp các emitter đã chết (IOException)
     */
    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        if (userEmitters.isEmpty()) return;

        userEmitters.forEach((userId, emitters) -> {
            List<SseEmitter> dead = new ArrayList<>();
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(SseEmitter.event().name("HEARTBEAT").data(""));
                } catch (IOException e) {
                    dead.add(emitter);
                }
            }
            emitters.removeAll(dead);
            if (emitters.isEmpty()) {
                userEmitters.remove(userId);
                adminUserIds.remove(userId);
            }
        });
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ─────────────────────────────────────────────────────────────────────────

    private void removeEmitter(UUID userId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = userEmitters.get(userId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                userEmitters.remove(userId);
                adminUserIds.remove(userId);
            }
        }
        log.debug("[SSE] Emitter removed: userId={}", userId);
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            log.warn("[SSE] Failed to serialize payload: {}", e.getMessage());
            return "{}";
        }
    }
}
