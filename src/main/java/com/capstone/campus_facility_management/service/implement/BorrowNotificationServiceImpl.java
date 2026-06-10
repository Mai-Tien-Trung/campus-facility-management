package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.utils.DurationDisplayUtil;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowInAppNotificationService;
import com.capstone.campus_facility_management.service.BorrowNotificationService;
import com.capstone.campus_facility_management.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowNotificationServiceImpl implements BorrowNotificationService {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));
    private static final DateTimeFormatter DATE_BUCKET_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final EmailService emailService;
    private final UserRepository userRepository;
    private final BorrowEmailIdempotencyService idempotencyService;
    private final BorrowInAppNotificationService inAppNotificationService;
    private final BorrowTimingProperties borrowTiming;

    @Value("${app.frontend.url:http://localhost:3000}")
    private String frontendUrl;

    // ─────────────────────────────────────────────────────────────────────────
    // Public hooks
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    public void onRequestCreated(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.ADMIN_NEW_REQUEST;
        broadcastAdmin(type, request, baseAdminModel(request));
        deferInApp(() -> inAppNotificationService.notifyAdmins(type, request));
    }

    @Override
    public void onRequestCancelled(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.ADMIN_CANCELLED;
        Map<String, Object> model = baseAdminModel(request);
        model.put("cancelledAt", formatDate(OffsetDateTime.now()));
        broadcastAdmin(type, request, model);
        deferInApp(() -> inAppNotificationService.notifyAdmins(type, request));
    }

    @Override
    public void onReturnSubmitted(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.ADMIN_RETURN_SUBMITTED;
        Map<String, Object> model = baseAdminModel(request);
        model.put("actualReturnDate", formatDate(request.getActualReturnDate()));
        broadcastAdmin(type, request, model);
        deferInApp(() -> inAppNotificationService.notifyAdmins(type, request));
    }

    @Override
    public void onRequestResolved(BorrowRequest request, BorrowStatus previousStatus) {
        BorrowStatus current = request.getStatus();
        if (current == previousStatus) {
            return;
        }
        if (current == BorrowStatus.APPROVED) {
            BorrowEmailType type = BorrowEmailType.USER_APPROVED;
            sendUser(type, request, userApprovedModel(request));
            deferInApp(() -> inAppNotificationService.notifyRequester(type, request));
            deferAfterCommit(() -> maybeRemindPickupIfDueSoon(request));
        } else if (current == BorrowStatus.REJECTED) {
            BorrowEmailType type = BorrowEmailType.USER_REJECTED;
            sendUser(type, request, userRejectedModel(request));
            deferInApp(() -> inAppNotificationService.notifyRequester(type, request));
        }
    }

    @Override
    public void onHandoverFinalized(BorrowRequest request, boolean collected) {
        if (collected) {
            BorrowEmailType type = BorrowEmailType.USER_HANDOVER_BORROWED;
            sendUser(type, request, userBorrowedModel(request));
            deferInApp(() -> inAppNotificationService.notifyRequester(type, request));
        } else {
            BorrowEmailType type = BorrowEmailType.USER_NOT_COLLECTED;
            sendUser(type, request, userNotCollectedModel(request));
            deferInApp(() -> inAppNotificationService.notifyRequester(type, request));
        }
    }

    @Override
    public void onPickupAutoExpired(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.USER_NOT_COLLECTED_AUTO;
        sendUser(type, request, userNotCollectedAutoModel(request));
        deferInApp(() -> inAppNotificationService.notifyRequester(type, request));
    }

    @Override
    public void onReturnCompleted(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.USER_RETURN_CONFIRMED;
        sendUser(type, request, userReturnedModel(request));
        deferInApp(() -> inAppNotificationService.notifyRequester(type, request));
    }

    @Override
    public void remindAdminStalePending(BorrowRequest request, long staleHours) {
        BorrowEmailType type = BorrowEmailType.ADMIN_STALE_PENDING;
        Map<String, Object> model = baseAdminModel(request);
        model.put("staleHours", staleHours);
        model.put("createdAt", formatDate(request.getCreatedAt()));
        broadcastAdminReminder(type, request, model);
        String extra = "chờ " + staleHours + " giờ";
        deferInApp(() -> inAppNotificationService.notifyAdminsReminder(type, request, extra));
    }

    @Override
    public void remindUserPickup(BorrowRequest request, Duration timeUntilDeadline) {
        BorrowEmailType type = BorrowEmailType.USER_PICKUP_REMINDER;
        Map<String, Object> model = baseUserModel(request);
        String timeLeftDisplay = formatTimeLeft(timeUntilDeadline);
        String gracePeriodDisplay = DurationDisplayUtil.formatVietnamese(
                borrowTiming.getPickup().getGracePeriod());
        model.put("timeLeftDisplay", timeLeftDisplay);
        model.put("gracePeriodDisplay", gracePeriodDisplay);
        sendUserReminder(type, request, model);
        String extra = "còn " + timeLeftDisplay;
        deferInApp(() -> inAppNotificationService.notifyRequesterReminder(type, request, extra));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Recipient routing
    // ─────────────────────────────────────────────────────────────────────────

    /**
     * Gửi U7 ngay khi đơn APPROVED và expectedBorrowDate nằm trong cửa sổ pickupBefore.
     * Bổ sung cho scheduler — tránh lỡ nhắc khi cron interval lớn hơn pickupBefore.
     */
    private void maybeRemindPickupIfDueSoon(BorrowRequest request) {
        if (request.getExpectedBorrowDate() == null) {
            return;
        }
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime expected = request.getExpectedBorrowDate();
        Duration pickupBefore = borrowTiming.getEmail().getReminder().getPickupBefore();
        OffsetDateTime reminderUpper = now.plus(pickupBefore);

        if (expected.isAfter(reminderUpper)) {
            return;
        }

        Duration timeLeft = expected.isAfter(now) ? Duration.between(now, expected) : Duration.ZERO;
        remindUserPickup(request, timeLeft);
    }

    private void broadcastAdmin(BorrowEmailType type, BorrowRequest request, Map<String, Object> model) {
        List<User> admins = userRepository.findActiveAdmins();
        if (admins.isEmpty()) {
            log.warn("[BorrowEmail] {} skipped — no active admin recipients (request {})",
                    type, request.getId());
            return;
        }
        for (User admin : admins) {
            sendOneShot(type, request, admin.getEmail(), model);
        }
    }

    private void broadcastAdminReminder(BorrowEmailType type, BorrowRequest request,
                                        Map<String, Object> model) {
        List<User> admins = userRepository.findActiveAdmins();
        if (admins.isEmpty()) {
            log.warn("[BorrowEmail] {} reminder skipped — no active admin recipients (request {})",
                    type, request.getId());
            return;
        }
        String bucket = dateBucket();
        for (User admin : admins) {
            sendBucketed(type, request, admin.getEmail(), model, bucket);
        }
    }

    private void sendUser(BorrowEmailType type, BorrowRequest request, Map<String, Object> model) {
        String email = lookupRequesterEmail(request);
        if (email == null) {
            return;
        }
        sendOneShot(type, request, email, model);
    }

    private void sendUserReminder(BorrowEmailType type, BorrowRequest request,
                                  Map<String, Object> model) {
        String email = lookupRequesterEmail(request);
        if (email == null) {
            return;
        }
        sendBucketed(type, request, email, model, dateBucket());
    }

    private String lookupRequesterEmail(BorrowRequest request) {
        UUID requesterId = request.getRequesterId();
        return userRepository.findById(requesterId)
                .map(User::getEmail)
                .orElseGet(() -> {
                    log.warn("[BorrowEmail] requester user not found: id={} for borrow request {}",
                            requesterId, request.getId());
                    return null;
                });
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Idempotent send
    // ─────────────────────────────────────────────────────────────────────────

    private void sendOneShot(BorrowEmailType type, BorrowRequest request, String recipient,
                             Map<String, Object> model) {
        UUID requestId = request.getId();
        deferAfterCommit(() -> {
            if (idempotencyService.markSent(requestId, type.name(), recipient)) {
                emailService.sendBorrowEmail(type, recipient, model);
            } else {
                log.debug("[BorrowEmail] {} skipped — already sent to {} for request {}",
                        type, recipient, requestId);
            }
        });
    }

    private void sendBucketed(BorrowEmailType type, BorrowRequest request, String recipient,
                              Map<String, Object> model, String bucket) {
        UUID requestId = request.getId();
        String key = type.name() + ":" + bucket;
        deferAfterCommit(() -> {
            if (idempotencyService.markSent(requestId, key, recipient)) {
                emailService.sendBorrowEmail(type, recipient, model);
            } else {
                log.debug("[BorrowEmail] {} reminder skipped — already sent to {} bucket={} request {}",
                        type, recipient, bucket, requestId);
            }
        });
    }

    /**
     * Hoãn thao tác gửi email cho tới khi transaction nghiệp vụ commit thành công.
     * Nếu không có transaction đang mở (vd: gọi từ scheduler), chạy luôn.
     */
    private void deferAfterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safeRun(action);
                }
            });
        } else {
            safeRun(action);
        }
    }

    private void safeRun(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            log.error("[BorrowEmail] deferred send failed: {}", e.getMessage(), e);
        }
    }

    private void deferInApp(Runnable action) {
        deferAfterCommit(() -> safeRunInApp(action));
    }

    private void safeRunInApp(Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            log.error("[InApp] notification failed: {}", e.getMessage(), e);
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Template model helpers
    // ─────────────────────────────────────────────────────────────────────────

    private Map<String, Object> baseAdminModel(BorrowRequest request) {
        Map<String, Object> model = baseModel(request);
        model.put("requesterDisplay", resolveRequesterDisplay(request));
        model.put("itemCount", request.getDetails().size() + " thiết bị");
        model.put("actionUrl", frontendUrl + "/admin/borrow-requests");
        return model;
    }

    private Map<String, Object> baseUserModel(BorrowRequest request) {
        Map<String, Object> model = baseModel(request);
        model.put("greeting", greetingFor(request));
        model.put("actionUrl", frontendUrl + "/user/borrows/" + request.getId());
        return model;
    }

    private Map<String, Object> userApprovedModel(BorrowRequest request) {
        return baseUserModel(request);
    }

    private Map<String, Object> userRejectedModel(BorrowRequest request) {
        Map<String, Object> model = baseUserModel(request);
        model.put("rejectReason", resolveRejectReason(request));
        return model;
    }

    private Map<String, Object> userBorrowedModel(BorrowRequest request) {
        return baseUserModel(request);
    }

    private Map<String, Object> userNotCollectedModel(BorrowRequest request) {
        Map<String, Object> model = baseUserModel(request);
        model.put("adminNote", request.getAdminNote());
        return model;
    }

    private Map<String, Object> userNotCollectedAutoModel(BorrowRequest request) {
        Map<String, Object> model = baseUserModel(request);
        model.put("gracePeriodDisplay", DurationDisplayUtil.formatVietnamese(
                borrowTiming.getPickup().getGracePeriod()));
        // CTA hợp lý hơn là dẫn về trang tạo đơn mới.
        model.put("actionUrl", frontendUrl + "/user/borrows/new");
        return model;
    }

    private Map<String, Object> userReturnedModel(BorrowRequest request) {
        Map<String, Object> model = baseUserModel(request);
        model.put("actualReturnDate", formatDate(request.getActualReturnDate()));
        return model;
    }

    private Map<String, Object> baseModel(BorrowRequest request) {
        Map<String, Object> model = new HashMap<>();
        model.put("requestCode", shortCode(request.getId()));
        model.put("eventPurpose", nullSafe(request.getEventPurpose()));
        model.put("eventLocation", nullSafe(request.getEventLocation()));
        model.put("expectedBorrowDate", formatDate(request.getExpectedBorrowDate()));
        model.put("expectedReturnDate", formatDate(request.getExpectedReturnDate()));
        return model;
    }

    private String resolveRequesterDisplay(BorrowRequest request) {
        return userRepository.findById(request.getRequesterId())
                .map(u -> {
                    String name = u.getFullName();
                    if (name == null || name.isBlank()) {
                        return u.getEmail();
                    }
                    return name + " (" + u.getEmail() + ")";
                })
                .orElse("Người dùng " + request.getRequesterId());
    }

    private String greetingFor(BorrowRequest request) {
        return userRepository.findById(request.getRequesterId())
                .map(u -> {
                    String name = u.getFullName();
                    if (name != null && !name.isBlank()) {
                        return "Chào " + name + ",";
                    }
                    return "Chào bạn,";
                })
                .orElse("Chào bạn,");
    }

    private String resolveRejectReason(BorrowRequest request) {
        if (request.getRejectReason() != null && !request.getRejectReason().isBlank()) {
            return request.getRejectReason();
        }
        // Fallback: gom các disapprove note theo dòng để giảng viên biết lý do.
        String joined = request.getDetails().stream()
                .filter(d -> d.isDisapprovedByAdmin() && d.getDisapproveNote() != null
                        && !d.getDisapproveNote().isBlank())
                .map(d -> "• " + d.getEquipment().getName() + ": " + d.getDisapproveNote())
                .reduce((a, b) -> a + "\n" + b)
                .orElse("");
        if (joined.isBlank()) {
            return "Vui lòng liên hệ quản trị viên để biết thêm chi tiết.";
        }
        return joined;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Formatting helpers
    // ─────────────────────────────────────────────────────────────────────────

    private String shortCode(UUID id) {
        if (id == null) return "";
        String hex = id.toString().replace("-", "");
        return "#" + hex.substring(0, Math.min(8, hex.length())).toUpperCase(Locale.ROOT);
    }

    private String formatDate(OffsetDateTime date) {
        if (date == null) return "";
        return DATE_TIME_FORMATTER.format(date.atZoneSameInstant(VN_ZONE));
    }

    private String formatTimeLeft(Duration timeLeft) {
        if (timeLeft == null || timeLeft.isZero() || timeLeft.isNegative()) {
            return "đã đến hạn";
        }
        return "khoảng " + DurationDisplayUtil.formatVietnamese(timeLeft);
    }

    private String dateBucket() {
        return DATE_BUCKET_FORMATTER.format(OffsetDateTime.now().atZoneSameInstant(VN_ZONE).toLocalDate());
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
