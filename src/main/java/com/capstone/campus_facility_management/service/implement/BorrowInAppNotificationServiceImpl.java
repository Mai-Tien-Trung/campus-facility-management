package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.BorrowEmailType;
import com.capstone.campus_facility_management.common.enums.InAppNotificationType;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.utils.DurationDisplayUtil;
import com.capstone.campus_facility_management.dto.response.BorrowNotificationPayload;
import com.capstone.campus_facility_management.dto.response.NotificationResponse;
import com.capstone.campus_facility_management.entity.AssetHandoverRequest;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.InAppNotification;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.repository.InAppNotificationRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.BorrowInAppNotificationService;
import com.capstone.campus_facility_management.service.SseNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BorrowInAppNotificationServiceImpl implements BorrowInAppNotificationService {

    private static final String REF_TYPE_BORROW = "borrow";
    private static final String REF_TYPE_EXTENSION = "extension";
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final BorrowTimingProperties borrowTiming;
    private final InAppNotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final BorrowInAppIdempotencyService idempotencyService;
    private final BorrowExtensionInAppIdempotencyService extensionIdempotencyService;
    private final SseNotificationService sseNotificationService;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyAdmins(BorrowEmailType emailType, BorrowRequest request) {
        InAppNotificationType type = InAppNotificationType.fromBorrowEmail(emailType);
        String body = buildBody(emailType, request, null);
        for (User admin : userRepository.findActiveAdmins()) {
            deliverOnce(request, type, admin.getId(), type.getDefaultTitle(), body);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyAdminsReminder(BorrowEmailType emailType, BorrowRequest request, String extraContext) {
        InAppNotificationType type = InAppNotificationType.fromBorrowEmail(emailType);
        String body = buildBody(emailType, request, extraContext);
        String idempotencyKey = type.name() + ":" + dateBucket();
        for (User admin : userRepository.findActiveAdmins()) {
            deliverBucketed(request, type, admin.getId(), idempotencyKey, type.getDefaultTitle(), body);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyRequester(BorrowEmailType emailType, BorrowRequest request) {
        notifyRequester(emailType, request, null);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyRequester(BorrowEmailType emailType, BorrowRequest request, String extraContext) {
        UUID requesterId = request.getRequesterId();
        if (!userRepository.existsById(requesterId)) {
            log.warn("[InApp] requester not found: {}", requesterId);
            return;
        }
        InAppNotificationType type = InAppNotificationType.fromBorrowEmail(emailType);
        String body = buildBody(emailType, request, extraContext);
        deliverOnce(request, type, requesterId, type.getDefaultTitle(), body);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyRequesterReminder(BorrowEmailType emailType, BorrowRequest request, String extraContext) {
        UUID requesterId = request.getRequesterId();
        if (!userRepository.existsById(requesterId)) {
            log.warn("[InApp] requester not found: {}", requesterId);
            return;
        }
        InAppNotificationType type = InAppNotificationType.fromBorrowEmail(emailType);
        String body = buildBody(emailType, request, extraContext);
        String idempotencyKey = type.name() + ":" + dateBucket();
        deliverBucketed(request, type, requesterId, idempotencyKey, type.getDefaultTitle(), body);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyRequesterExtension(BorrowEmailType emailType, BorrowExtensionRequest extension,
                                         String body) {
        BorrowRequest borrow = extension.getBorrowRequest();
        UUID requesterId = borrow.getRequesterId();
        if (!userRepository.existsById(requesterId)) {
            log.warn("[InApp] requester not found: {}", requesterId);
            return;
        }
        InAppNotificationType type = InAppNotificationType.fromBorrowEmail(emailType);
        deliverExtensionOnce(extension, borrow, type, requesterId, type.getDefaultTitle(), body);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyAdminsExtensionConflict(BorrowExtensionRequest extension, String body) {
        BorrowRequest borrow = extension.getBorrowRequest();
        InAppNotificationType type = InAppNotificationType.EXTENSION_CONFLICT;
        for (User admin : userRepository.findActiveAdmins()) {
            deliverExtensionOnce(extension, borrow, type, admin.getId(), type.getDefaultTitle(), body);
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notifyRequesterHandover(BorrowEmailType emailType, AssetHandoverRequest handover) {
        BorrowRequest request = switch (emailType) {
            case USER_HANDOVER_REQUESTED -> handover.getToBorrow();
            case USER_HANDOVER_ACCEPTED, USER_HANDOVER_REJECTED -> handover.getFromBorrow();
            default -> throw new IllegalArgumentException("Not a handover notification type: " + emailType);
        };
        UUID requesterId = request.getRequesterId();
        if (!userRepository.existsById(requesterId)) {
            log.warn("[InApp] requester not found: {}", requesterId);
            return;
        }
        InAppNotificationType type = InAppNotificationType.fromBorrowEmail(emailType);
        String body = buildHandoverInAppBody(emailType, handover);
        deliverOnce(request, type, requesterId, type.getDefaultTitle(), body);
    }

    private void deliverExtensionOnce(BorrowExtensionRequest extension, BorrowRequest borrow,
                                      InAppNotificationType type, UUID userId,
                                      String title, String body) {
        if (!extensionIdempotencyService.markSent(extension.getId(), type.name(), userId)) {
            log.debug("[InApp] {} skipped for user {} extension {}", type, userId, extension.getId());
            return;
        }
        persistAndPushExtension(extension, borrow, type, userId, title, body);
    }

    private void persistAndPushExtension(BorrowExtensionRequest extension, BorrowRequest borrow,
                                         InAppNotificationType type, UUID userId,
                                         String title, String body) {
        InAppNotification saved = notificationRepository.save(InAppNotification.builder()
                .userId(userId)
                .type(type.name())
                .title(title)
                .body(body)
                .refId(borrow.getId())
                .refType(REF_TYPE_EXTENSION)
                .read(false)
                .build());

        BorrowNotificationPayload payload = BorrowNotificationPayload.builder()
                .type(type.name())
                .requestId(borrow.getId())
                .eventPurpose(borrow.getEventPurpose())
                .status(borrow.getStatus())
                .message(body)
                .timestamp(OffsetDateTime.now())
                .build();

        NotificationResponse sseData = NotificationResponse.builder()
                .id(saved.getId())
                .type(saved.getType())
                .title(saved.getTitle())
                .message(saved.getBody())
                .isRead(false)
                .referenceId(saved.getRefId())
                .createdAt(saved.getCreatedAt())
                .build();

        sseNotificationService.sendToUser(userId, type.name(), sseData);
        log.debug("[InApp] {} persisted + SSE for user {} extension {}", type, userId, extension.getId());
    }

    private void deliverOnce(BorrowRequest request, InAppNotificationType type, UUID userId,
                             String title, String body) {
        if (!idempotencyService.markSent(request.getId(), type.name(), userId)) {
            log.debug("[InApp] {} skipped for user {} request {}", type, userId, request.getId());
            return;
        }
        persistAndPush(request, type, userId, title, body);
    }

    private void deliverBucketed(BorrowRequest request, InAppNotificationType type, UUID userId,
                                 String idempotencyKey, String title, String body) {
        if (!idempotencyService.markSent(request.getId(), idempotencyKey, userId)) {
            log.debug("[InApp] {} reminder skipped for user {} request {}", idempotencyKey, userId, request.getId());
            return;
        }
        persistAndPush(request, type, userId, title, body);
    }

    private void persistAndPush(BorrowRequest request, InAppNotificationType type, UUID userId,
                                String title, String body) {
        InAppNotification saved = notificationRepository.save(InAppNotification.builder()
                .userId(userId)
                .type(type.name())
                .title(title)
                .body(body)
                .refId(request.getId())
                .refType(REF_TYPE_BORROW)
                .read(false)
                .build());

        BorrowNotificationPayload payload = BorrowNotificationPayload.builder()
                .type(type.name())
                .requestId(request.getId())
                .eventPurpose(request.getEventPurpose())
                .status(request.getStatus())
                .message(body)
                .timestamp(OffsetDateTime.now())
                .build();

        NotificationResponse sseData = NotificationResponse.builder()
                .id(saved.getId())
                .type(saved.getType())
                .title(saved.getTitle())
                .message(saved.getBody())
                .isRead(false)
                .referenceId(saved.getRefId())
                .createdAt(saved.getCreatedAt())
                .build();

        sseNotificationService.sendToUser(userId, type.name(), sseData);
        log.debug("[InApp] {} persisted + SSE for user {} request {}", type, userId, request.getId());
    }

    private String buildBody(BorrowEmailType emailType, BorrowRequest request, String extra) {
        String purpose = request.getEventPurpose() != null ? request.getEventPurpose() : "Đơn mượn";
        String location = request.getEventLocation() != null && !request.getEventLocation().isBlank()
                ? " · " + request.getEventLocation() : "";

        return switch (emailType) {
            case ADMIN_NEW_REQUEST -> "Có đơn mượn mới: " + purpose + location
                    + ". Nhận dự kiến: " + formatDate(request.getExpectedBorrowDate());
            case ADMIN_RETURN_SUBMITTED -> "Giảng viên đã nộp trả thiết bị cho \"" + purpose + "\".";
            case ADMIN_STALE_PENDING -> "Đơn \"" + purpose + "\" đang chờ duyệt"
                    + (extra != null ? " (" + extra + ")" : "") + ".";
            case ADMIN_CANCELLED -> "Đơn \"" + purpose + "\" đã bị người mượn huỷ.";
            case USER_APPROVED -> "Đơn \"" + purpose + "\" đã được duyệt. Nhận: "
                    + formatDate(request.getExpectedBorrowDate()) + ", trả: "
                    + formatDate(request.getExpectedReturnDate());
            case USER_REJECTED -> extra != null && !extra.isBlank()
                    ? "Đơn \"" + purpose + "\" đã bị từ chối. Lý do: " + extra
                    : "Đơn \"" + purpose + "\" đã bị từ chối vì không đủ thiết bị trong khung giờ đã chọn.";
            case USER_HANDOVER_BORROWED -> "Thiết bị cho \"" + purpose + "\" đã được bàn giao. Hạn trả: "
                    + formatDate(request.getExpectedReturnDate());
            case USER_NOT_COLLECTED -> "Đơn \"" + purpose + "\" được ghi nhận không đến nhận.";
            case USER_NOT_COLLECTED_AUTO -> "Đơn \"" + purpose + "\" đã hết hạn nhận thiết bị (tự động sau "
                    + DurationDisplayUtil.formatVietnamese(borrowTiming.getPickup().getGracePeriod()) + ").";
            case USER_RETURN_CONFIRMED -> "Đơn \"" + purpose + "\" đã hoàn tất — admin đã xác nhận trả.";
            case USER_PICKUP_REMINDER -> "Nhắc nhận thiết bị cho \"" + purpose + "\""
                    + (extra != null ? " — " + extra : "") + ".";
            case USER_EXTENSION_APPROVED, USER_EXTENSION_REJECTED ->
                    "Thông báo gia hạn cho \"" + purpose + "\".";
            case USER_RETURN_REMINDER -> "Sắp đến hạn trả thiết bị cho \"" + purpose + "\""
                    + (extra != null ? " — " + extra : "") + ".";
            case ADMIN_BORROW_OVERDUE -> {
                String requester = resolveUserDisplay(
                        userRepository.findById(request.getRequesterId()).orElse(null));
                String deadline = request.getExpectedReturnDate() != null
                        ? " Hạn trả: " + formatDate(request.getExpectedReturnDate()) + "."
                        : "";
                yield requester + " — đơn \"" + purpose + "\" đã quá hạn trả và cần xử lý." + deadline;
            }
            case ADMIN_HANDOVER_SHORTAGE -> "Đơn \"" + purpose + "\" thiếu hàng sau bàn giao A→B"
                    + (extra != null ? " — " + extra : "") + ".";
            case USER_HANDOVER_REQUESTED -> "Bạn nhận được yêu cầu bàn giao thiết bị cho đơn \"" + purpose + "\".";
            case USER_HANDOVER_ACCEPTED -> "Yêu cầu bàn giao thiết bị cho đơn \"" + purpose + "\" đã được chấp nhận.";
            case USER_HANDOVER_REJECTED -> "Yêu cầu bàn giao thiết bị cho đơn \"" + purpose + "\" đã bị từ chối.";
            case USER_QUANTITY_REDUCED -> "Số lượng thiết bị trong đơn \"" + purpose + "\" đã được điều chỉnh do kho không đủ hàng.";
            case BLACKLIST_WARNING ->
                    "Tài khoản của bạn hiện đang bị hạn chế. Vui lòng kiểm tra email để biết chi tiết.";
        };
    }

    private String buildHandoverInAppBody(BorrowEmailType emailType, AssetHandoverRequest handover) {
        User fromUser = userRepository.findById(handover.getFromBorrow().getRequesterId()).orElse(null);
        User toUser = userRepository.findById(handover.getToBorrow().getRequesterId()).orElse(null);
        String fromLabel = resolveUserDisplay(fromUser);
        String toLabel = resolveUserDisplay(toUser);
        String equipment = handover.getEquipment() != null ? handover.getEquipment().getName() : "Thiết bị";
        String purpose = handover.getToBorrow().getEventPurpose() != null
                ? handover.getToBorrow().getEventPurpose()
                : "Đơn mượn";

        return switch (emailType) {
            case USER_HANDOVER_REQUESTED ->
                    fromLabel + " gửi yêu cầu bàn giao \"" + equipment + "\" cho đơn \"" + purpose + "\".";
            case USER_HANDOVER_ACCEPTED ->
                    toLabel + " đã chấp nhận bàn giao \"" + equipment + "\" cho đơn \"" + purpose + "\".";
            case USER_HANDOVER_REJECTED -> {
                String base = toLabel + " đã từ chối bàn giao \"" + equipment + "\" cho đơn \"" + purpose + "\".";
                String reason = handover.getRejectReason();
                if (reason != null && !reason.isBlank()) {
                    yield base + " Lý do: " + reason.trim();
                }
                yield base;
            }
            default -> throw new IllegalArgumentException("Not a handover notification type: " + emailType);
        };
    }

    private String resolveUserDisplay(User user) {
        if (user == null) {
            return "Giảng viên";
        }
        String name = user.getFullName();
        String email = user.getEmail();
        if (name != null && !name.isBlank()) {
            if (email != null && !email.isBlank()) {
                return name + " (" + email + ")";
            }
            return name;
        }
        if (email != null && !email.isBlank()) {
            return email;
        }
        return "Giảng viên";
    }

    private String formatDate(OffsetDateTime date) {
        if (date == null) return "";
        return DATE_TIME_FORMATTER.format(date.atZoneSameInstant(VN_ZONE));
    }

    private String dateBucket() {
        return OffsetDateTime.now().atZoneSameInstant(VN_ZONE).toLocalDate()
                .format(DateTimeFormatter.ISO_LOCAL_DATE);
    }
}
