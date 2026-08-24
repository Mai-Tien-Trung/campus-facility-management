package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.InAppNotificationType;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.utils.DurationDisplayUtil;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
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
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowNotificationServiceImpl implements BorrowNotificationService {

    /** Gmail: A1, A2, U1, U2, U6, U7 (một lần/đơn) + overdue/handover types. */
    private static final Set<BorrowEmailType> EMAIL_ENABLED = EnumSet.of(
            BorrowEmailType.ADMIN_NEW_REQUEST,
            BorrowEmailType.ADMIN_RETURN_SUBMITTED,
            BorrowEmailType.USER_APPROVED,
            BorrowEmailType.USER_REJECTED,
            BorrowEmailType.USER_RETURN_CONFIRMED,
            BorrowEmailType.USER_PICKUP_REMINDER,
            BorrowEmailType.USER_EXTENSION_APPROVED,
            BorrowEmailType.USER_EXTENSION_REJECTED,
            BorrowEmailType.USER_RETURN_REMINDER,
            BorrowEmailType.ADMIN_BORROW_OVERDUE,
            BorrowEmailType.USER_HANDOVER_REQUESTED,
            BorrowEmailType.USER_HANDOVER_ACCEPTED,
            BorrowEmailType.USER_HANDOVER_REJECTED,
            BorrowEmailType.ADMIN_HANDOVER_SHORTAGE,
            BorrowEmailType.USER_EQUIPMENT_REPLACED,
            BorrowEmailType.USER_QUANTITY_REDUCED);

    /** In-app: không gửi A4 (huỷ DRAFT), U3 (bàn giao tại chỗ), U7 (chỉ Gmail). */
    private static final Set<BorrowEmailType> IN_APP_ENABLED = EnumSet.of(
            BorrowEmailType.ADMIN_NEW_REQUEST,
            BorrowEmailType.ADMIN_RETURN_SUBMITTED,
            BorrowEmailType.ADMIN_STALE_PENDING,
            BorrowEmailType.USER_APPROVED,
            BorrowEmailType.USER_REJECTED,
            BorrowEmailType.USER_NOT_COLLECTED,
            BorrowEmailType.USER_NOT_COLLECTED_AUTO,
            BorrowEmailType.USER_RETURN_CONFIRMED,
            BorrowEmailType.USER_EXTENSION_APPROVED,
            BorrowEmailType.ADMIN_BORROW_OVERDUE,
            BorrowEmailType.USER_HANDOVER_REQUESTED,
            BorrowEmailType.USER_HANDOVER_ACCEPTED,
            BorrowEmailType.USER_HANDOVER_REJECTED,
            BorrowEmailType.USER_EXTENSION_REJECTED,
            BorrowEmailType.ADMIN_HANDOVER_SHORTAGE);

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final EmailService emailService;
    private final UserRepository userRepository;
    private final BorrowEmailIdempotencyService idempotencyService;
    private final BorrowExtensionEmailIdempotencyService extensionEmailIdempotencyService;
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
        broadcastAdminEmail(type, request, baseAdminModel(request));
        deferInApp(type, () -> inAppNotificationService.notifyAdmins(type, request));
    }

    @Override
    public void onRequestCancelled(BorrowRequest request) {
        // DRAFT cancel — admin chưa thấy đơn; không gửi email hay in-app.
    }

    @Override
    public void onReturnSubmitted(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.ADMIN_RETURN_SUBMITTED;
        Map<String, Object> model = baseAdminModel(request, EquipmentNoteMode.RETURN);
        model.put("actualReturnDate", formatDate(request.getActualReturnDate()));
        broadcastAdminEmail(type, request, model);
        deferInApp(type, () -> inAppNotificationService.notifyAdmins(type, request));
    }

    @Override
    public void onRequestResolved(BorrowRequest request, BorrowStatus previousStatus) {
        BorrowStatus current = request.getStatus();
        if (current == previousStatus) {
            return;
        }
        if (current == BorrowStatus.APPROVED) {
            BorrowEmailType type = BorrowEmailType.USER_APPROVED;
            sendUserEmail(type, request, userApprovedModel(request));
            deferInApp(type, () -> inAppNotificationService.notifyRequester(type, request));
        } else if (current == BorrowStatus.REJECTED) {
            BorrowEmailType type = BorrowEmailType.USER_REJECTED;
            sendUserEmail(type, request, userRejectedModel(request));
            String reason = resolveRejectReason(request).replace('\n', ' ').trim();
            deferInApp(type, () -> inAppNotificationService.notifyRequester(type, request, reason));
        }
    }

    @Override
    public void onHandoverFinalized(BorrowRequest request, boolean collected) {
        if (collected) {
            // Bàn giao tại chỗ — không email, không in-app.
            return;
        }
        BorrowEmailType type = BorrowEmailType.USER_NOT_COLLECTED;
        deferInApp(type, () -> inAppNotificationService.notifyRequester(type, request));
    }

    @Override
    public void onPickupAutoExpired(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.USER_NOT_COLLECTED_AUTO;
        deferInApp(type, () -> inAppNotificationService.notifyRequester(type, request));
    }

    @Override
    public void onReturnCompleted(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.USER_RETURN_CONFIRMED;
        sendUserEmail(type, request, userReturnedModel(request));
        deferInApp(type, () -> inAppNotificationService.notifyRequester(type, request));
    }

    @Override
    public void remindAdminStalePending(BorrowRequest request, long staleHours) {
        BorrowEmailType type = BorrowEmailType.ADMIN_STALE_PENDING;
        String extra = "chờ " + staleHours + " giờ";
        deferInApp(type, () -> inAppNotificationService.notifyAdminsReminder(type, request, extra));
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
        sendUserEmail(type, request, model);
    }

    @Override
    public void onExtensionApproved(BorrowExtensionRequest extension, boolean byAdmin) {
        BorrowRequest borrow = extension.getBorrowRequest();
        BorrowEmailType type = BorrowEmailType.USER_EXTENSION_APPROVED;
        Map<String, Object> model = extensionUserModel(extension, borrow, byAdmin);
        sendExtensionUserEmail(type, extension, model);
        deferInApp(type, () -> inAppNotificationService.notifyRequesterExtension(
                type, extension, extensionApprovedBody(extension, borrow, byAdmin)));
    }

    @Override
    public void onExtensionRejected(BorrowExtensionRequest extension, boolean byAdmin) {
        BorrowRequest borrow = extension.getBorrowRequest();
        BorrowEmailType type = BorrowEmailType.USER_EXTENSION_REJECTED;
        Map<String, Object> model = extensionUserModel(extension, borrow, byAdmin);
        model.put("rejectReason", nullSafe(extension.getRejectReason()));
        sendExtensionUserEmail(type, extension, model);
        deferInApp(type, () -> inAppNotificationService.notifyRequesterExtension(
                type, extension, extensionRejectedBody(extension, borrow)));
    }

    @Override
    public void onExtensionConflictOpened(BorrowExtensionRequest extension) {
        BorrowRequest borrow = extension.getBorrowRequest();
        InAppNotificationType type = InAppNotificationType.EXTENSION_CONFLICT;
        String body = "Yêu cầu gia hạn cho \"" + nullSafe(borrow.getEventPurpose())
                + "\" cần admin giải quyết xung đột với đơn mượn khác.";
        deferInAppExtension(type, () ->
                inAppNotificationService.notifyAdminsExtensionConflict(extension, body));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Overdue workflow notifications
    // ─────────────────────────────────────────────────────────────────────────

    @Override
    public void remindUserReturnDeadline(BorrowRequest request, java.time.Duration timeUntilDeadline) {
        BorrowEmailType type = BorrowEmailType.USER_RETURN_REMINDER;
        Map<String, Object> model = baseUserModel(request);
        model.put("timeLeftDisplay", formatTimeLeft(timeUntilDeadline));
        model.put("expectedReturnDate", formatDate(request.getExpectedReturnDate()));
        sendUserEmail(type, request, model);
        deferInApp(type, () -> inAppNotificationService.notifyRequesterReminder(
                type, request, "Còn " + formatTimeLeft(timeUntilDeadline) + " đến hạn trả thiết bị."));
    }

    @Override
    public void onBorrowOverdue(BorrowRequest request) {
        BorrowEmailType type = BorrowEmailType.ADMIN_BORROW_OVERDUE;
        Map<String, Object> model = baseAdminModel(request);
        model.put("expectedReturnDate", formatDate(request.getExpectedReturnDate()));
        model.put("actionUrl", frontendUrl + "/admin/overdue");
        broadcastAdminEmail(type, request, model);
        deferInApp(type, () -> inAppNotificationService.notifyAdmins(type, request));
    }

    @Override
    public void onHandoverRequested(AssetHandoverRequest handover) {
        BorrowEmailType type = BorrowEmailType.USER_HANDOVER_REQUESTED;
        BorrowRequest toBorrow = handover.getToBorrow();
        Map<String, Object> model = buildHandoverModel(handover);
        model.put("greeting", greetingFor(toBorrow));
        model.put("actionUrl", frontendUrl + "/user/handovers/" + handover.getId());

        String email = lookupRequesterEmail(toBorrow);
        if (email != null) {
            sendOneShot(type, toBorrow, email, model);
        }
        deferInApp(type, () -> inAppNotificationService.notifyRequester(type, toBorrow));
    }

    @Override
    public void onHandoverAccepted(AssetHandoverRequest handover) {
        BorrowEmailType type = BorrowEmailType.USER_HANDOVER_ACCEPTED;
        BorrowRequest fromBorrow = handover.getFromBorrow();
        Map<String, Object> model = buildHandoverModel(handover);
        model.put("greeting", greetingFor(fromBorrow));
        model.put("actionUrl", frontendUrl + "/user/borrows/" + fromBorrow.getId());

        String email = lookupRequesterEmail(fromBorrow);
        if (email != null) {
            sendOneShot(type, fromBorrow, email, model);
        }
        deferInApp(type, () -> inAppNotificationService.notifyRequester(type, fromBorrow));
    }

    @Override
    public void onHandoverRejected(AssetHandoverRequest handover) {
        BorrowEmailType type = BorrowEmailType.USER_HANDOVER_REJECTED;
        BorrowRequest fromBorrow = handover.getFromBorrow();
        Map<String, Object> model = buildHandoverModel(handover);
        model.put("greeting", greetingFor(fromBorrow));
        model.put("rejectReason", nullSafe(handover.getRejectReason()));
        model.put("actionUrl", frontendUrl + "/user/borrows/" + fromBorrow.getId());

        String email = lookupRequesterEmail(fromBorrow);
        if (email != null) {
            sendOneShot(type, fromBorrow, email, model);
        }
        deferInApp(type, () -> inAppNotificationService.notifyRequester(type, fromBorrow));
    }

    @Override
    public void onHandoverShortage(BorrowRequest toBorrow, BorrowRequestDetail toDetail,
                                   int unmetQuantity, String equipmentName) {
        BorrowEmailType type = BorrowEmailType.ADMIN_HANDOVER_SHORTAGE;
        Map<String, Object> model = baseAdminModel(toBorrow, EquipmentNoteMode.REDUCTION);
        model.put("equipmentName", equipmentName);
        model.put("unmetQuantity", unmetQuantity);
        model.put("heldQuantity", toDetail.getOutstandingQuantity());
        model.put("requestedQuantity", toDetail.getRequestedQuantity());
        model.put("actionUrl", frontendUrl + "/admin/borrow-requests?status=APPROVED");
        broadcastAdminEmail(type, toBorrow, model);
        deferInApp(type, () -> inAppNotificationService.notifyAdmins(type, toBorrow));
        log.info("Handover shortage notified: borrow={}, equipment={}, unmet={}", 
                toBorrow.getId(), equipmentName, unmetQuantity);
    }

    @Override
    public void onEquipmentReplaced(BorrowRequest request, BorrowRequestDetail detail,
                                    int replacedCount, String equipmentName) {
        BorrowEmailType type = BorrowEmailType.USER_EQUIPMENT_REPLACED;
        Map<String, Object> model = baseUserModel(request);
        model.put("equipmentName", equipmentName);
        model.put("replacedCount", replacedCount);
        model.put("requestedQuantity", detail.getRequestedQuantity());
        sendUserEmail(type, request, model);
        log.info("Equipment replaced notification sent: borrow={}, equipment={}, replaced={}",
                request.getId(), equipmentName, replacedCount);
    }

    @Override
    public void onQuantityAutoReduced(BorrowRequest request, BorrowRequestDetail detail,
                                      int unmet, int originalQty, int reducedTo, String equipmentName) {
        BorrowEmailType type = BorrowEmailType.USER_QUANTITY_REDUCED;
        Map<String, Object> model = baseUserModel(request, EquipmentNoteMode.REDUCTION);
        model.put("equipmentName", equipmentName);
        model.put("unmetQuantity", unmet);
        model.put("originalQuantity", originalQty);
        model.put("reducedQuantity", reducedTo);
        sendUserEmail(type, request, model);
        log.info("Quantity auto-reduced notification sent: borrow={}, equipment={}, {}→{}",
                request.getId(), equipmentName, originalQty, reducedTo);
    }

    private Map<String, Object> buildHandoverModel(AssetHandoverRequest handover) {
        Map<String, Object> model = new HashMap<>();
        model.put("equipmentName", handover.getEquipment().getName());
        model.put("managementType", handover.getManagementType().name());
        model.put("fromEventPurpose", nullSafe(handover.getFromBorrow().getEventPurpose()));
        model.put("toEventPurpose", nullSafe(handover.getToBorrow().getEventPurpose()));
        model.put("toBorrowDate", formatDate(handover.getToBorrow().getExpectedBorrowDate()));
        if (handover.getTransferQuantity() != null) {
            model.put("transferQuantity", handover.getTransferQuantity());
        }
        if (handover.getSkus() != null && !handover.getSkus().isEmpty()) {
            model.put("skuCodes", handover.getSkus().stream()
                    .map(com.capstone.campus_facility_management.entity.AssetHandoverSku::getSkuCode)
                    .toList().toString());
        }
        return model;
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Recipient routing
    // ─────────────────────────────────────────────────────────────────────────

    private void broadcastAdminEmail(BorrowEmailType type, BorrowRequest request, Map<String, Object> model) {
        if (!EMAIL_ENABLED.contains(type)) {
            return;
        }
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

    private void sendUserEmail(BorrowEmailType type, BorrowRequest request, Map<String, Object> model) {
        if (!EMAIL_ENABLED.contains(type)) {
            return;
        }
        String email = lookupRequesterEmail(request);
        if (email == null) {
            return;
        }
        sendOneShot(type, request, email, model);
    }

    private void sendExtensionUserEmail(BorrowEmailType type, BorrowExtensionRequest extension,
                                      Map<String, Object> model) {
        if (!EMAIL_ENABLED.contains(type)) {
            return;
        }
        BorrowRequest borrow = extension.getBorrowRequest();
        String email = lookupRequesterEmail(borrow);
        if (email == null) {
            return;
        }
        UUID extensionId = extension.getId();
        deferAfterCommit(() -> {
            if (extensionEmailIdempotencyService.markSent(extensionId, type.name(), email)) {
                emailService.sendBorrowEmail(type, email, model);
            } else {
                log.debug("[BorrowExtensionEmail] {} skipped — already sent to {} for extension {}",
                        type, email, extensionId);
            }
        });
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

    private void deferInApp(BorrowEmailType type, Runnable action) {
        if (!IN_APP_ENABLED.contains(type)) {
            return;
        }
        deferAfterCommit(() -> safeRunInApp(action));
    }

    private void deferInAppExtension(InAppNotificationType type, Runnable action) {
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

    private enum EquipmentNoteMode {
        NONE,
        DISAPPROVE,
        RETURN,
        REDUCTION,
        REQUEST_ADMIN
    }

    private Map<String, Object> baseAdminModel(BorrowRequest request) {
        return baseAdminModel(request, EquipmentNoteMode.NONE);
    }

    private Map<String, Object> baseAdminModel(BorrowRequest request, EquipmentNoteMode noteMode) {
        Map<String, Object> model = baseModel(request);
        model.put("requesterDisplay", resolveRequesterDisplay(request));
        putEquipmentLines(model, request, noteMode);
        model.put("actionUrl", frontendUrl + "/admin/borrow-requests");
        return model;
    }

    private Map<String, Object> baseUserModel(BorrowRequest request) {
        return baseUserModel(request, EquipmentNoteMode.NONE);
    }

    private Map<String, Object> baseUserModel(BorrowRequest request, EquipmentNoteMode noteMode) {
        Map<String, Object> model = baseModel(request);
        model.put("greeting", greetingFor(request));
        model.put("actionUrl", frontendUrl + "/user/borrows/" + request.getId());
        putEquipmentLines(model, request, noteMode);
        return model;
    }

    private Map<String, Object> userApprovedModel(BorrowRequest request) {
        return baseUserModel(request);
    }

    private Map<String, Object> userRejectedModel(BorrowRequest request) {
        Map<String, Object> model = baseUserModel(request, EquipmentNoteMode.DISAPPROVE);
        model.put("rejectReason", resolveRejectReason(request));
        return model;
    }

    private Map<String, Object> userReturnedModel(BorrowRequest request) {
        Map<String, Object> model = baseUserModel(request, EquipmentNoteMode.RETURN);
        model.put("actualReturnDate", formatDate(request.getActualReturnDate()));
        return model;
    }

    private void putEquipmentLines(Map<String, Object> model, BorrowRequest request, EquipmentNoteMode mode) {
        List<Map<String, Object>> lines = buildEquipmentLines(request, mode);
        model.put("equipmentLines", lines);
        model.put("showLineNotes", lines.stream()
                .anyMatch(line -> {
                    Object note = line.get("note");
                    return note != null && !note.toString().isBlank();
                }));
    }

    private List<Map<String, Object>> buildEquipmentLines(BorrowRequest request, EquipmentNoteMode mode) {
        String requestAdminNote = mode == EquipmentNoteMode.REQUEST_ADMIN
                ? nullSafe(request.getAdminNote())
                : "";
        Function<BorrowRequestDetail, String> noteResolver = switch (mode) {
            case DISAPPROVE -> d -> d.isDisapprovedByAdmin() ? nullSafe(d.getDisapproveNote()) : "";
            case RETURN -> d -> nullSafe(d.getReturnNote());
            case REDUCTION -> d -> nullSafe(d.getQuantityReductionNote());
            case REQUEST_ADMIN -> d -> requestAdminNote;
            case NONE -> d -> "";
        };

        List<Map<String, Object>> lines = new ArrayList<>();
        for (BorrowRequestDetail detail : request.getDetails()) {
            Map<String, Object> line = new HashMap<>();
            line.put("name", detail.getEquipment() != null
                    ? nullSafe(detail.getEquipment().getName())
                    : "Thiết bị");
            line.put("quantity", detail.getRequestedQuantity());
            line.put("note", noteResolver.apply(detail));
            line.put("pickupLocation", nullSafe(detail.getPickupLocation()));
            lines.add(line);
        }
        return lines;
    }

    private Map<String, Object> extensionUserModel(BorrowExtensionRequest extension,
                                                   BorrowRequest borrow, boolean byAdmin) {
        Map<String, Object> model = baseUserModel(borrow);
        model.put("originalReturnDate", formatDate(extension.getOriginalReturnDate()));
        model.put("newReturnDate", formatDate(extension.getNewReturnDate()));
        model.put("extensionReason", nullSafe(extension.getReason()));
        model.put("approvedByAdmin", byAdmin);
        model.put("approvalMessage", byAdmin
                ? "Quản trị viên đã duyệt yêu cầu gia hạn mượn thiết bị của bạn."
                : "Hệ thống đã tự động duyệt yêu cầu gia hạn vì thiết bị còn trống trong khoảng thời gian gia hạn.");
        return model;
    }

    private String extensionApprovedBody(BorrowExtensionRequest extension, BorrowRequest borrow,
                                         boolean byAdmin) {
        String purpose = nullSafe(borrow.getEventPurpose());
        String prefix = byAdmin ? "Admin đã duyệt gia hạn" : "Gia hạn đã được tự động duyệt";
        return prefix + " cho \"" + purpose + "\". Hạn trả mới: "
                + formatDate(extension.getNewReturnDate()) + ".";
    }

    private String extensionRejectedBody(BorrowExtensionRequest extension, BorrowRequest borrow) {
        String purpose = nullSafe(borrow.getEventPurpose());
        String reason = extension.getRejectReason();
        if (reason != null && !reason.isBlank()) {
            return "Yêu cầu gia hạn cho \"" + purpose + "\" đã bị từ chối. Lý do: " + reason;
        }
        return "Yêu cầu gia hạn cho \"" + purpose + "\" đã bị từ chối.";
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

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }
}
