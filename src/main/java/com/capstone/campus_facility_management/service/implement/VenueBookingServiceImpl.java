package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckoutType;
import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.response.venueBooking.VenueBookingResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.BookingExtensionService;
import com.capstone.campus_facility_management.service.EmailService;
import com.capstone.campus_facility_management.service.UserBlacklistService;
import com.capstone.campus_facility_management.service.VenueBookingService;
import com.capstone.campus_facility_management.service.VenueInAppNotificationService;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
import com.capstone.campus_facility_management.config.VenueBookingProperties;
import com.capstone.campus_facility_management.common.enums.VenueEmailType;
import com.capstone.campus_facility_management.dto.request.venueBooking.VenueBookingUpdateRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@Slf4j
public class VenueBookingServiceImpl implements VenueBookingService {

    private static final String MANUAL_CHECKOUT_NOTE = "Người dùng đã chủ động check-out trước khi hết giờ đặt.";
    private static final String AUTO_CHECKOUT_NOTE = "Hệ thống tự hoàn thành do đã hết giờ đặt.";
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));
    private static final DateTimeFormatter DATE_ONLY_FORMATTER =
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

    private final VenueBookingRepository venueBookingRepository;
    private final VenueRepository venueRepository;
    private final UserRepository userRepository;
    private final UserBlacklistService blacklistService;
    private final BookingExtensionService extensionService;
    private final EmailService emailService;
    private final VenueInAppNotificationService venueInAppNotificationService;
    private final VenueBookingProperties venueBookingProperties;
    private final Clock clock;

    public VenueBookingServiceImpl(
            VenueBookingRepository venueBookingRepository,
            VenueRepository venueRepository,
            UserRepository userRepository,
            UserBlacklistService blacklistService,
            BookingExtensionService extensionService,
            EmailService emailService,
            VenueInAppNotificationService venueInAppNotificationService,
            VenueBookingProperties venueBookingProperties,
            Clock clock) {
        this.venueBookingRepository = venueBookingRepository;
        this.venueRepository = venueRepository;
        this.userRepository = userRepository;
        this.blacklistService = blacklistService;
        this.extensionService = extensionService;
        this.emailService = emailService;
        this.venueInAppNotificationService = venueInAppNotificationService;
        this.venueBookingProperties = venueBookingProperties;
        this.clock = clock;
    }

    @jakarta.annotation.PostConstruct
    public void init() {
        VenueBookingValidator.setProperties(venueBookingProperties);
    }

    /**
     * Cửa sổ hủy booking (giờ) — BE spec mục 3.2.
     * Sau khoảng này, booking không thể tự hủy mà phải liên hệ admin.
     */
    @Value("${app.booking.cancel-window-hours:1}")
    private int cancelWindowHours;

    /**
     * Thời gian tối thiểu trước khi sự kiện bắt đầu để được phép check-in (phút).
     */
    @Value("${app.booking.check-in-advance-minutes:30}")
    private int checkInAdvanceMinutes;

    /**
     * Grace window after {@code startTime} (phút) trong khoảng thời gian đó user
     * vẫn có thể check-in. Sau khoảng này (mặc định 15 phút) check-in bị đóng
     * lại — booking không thể được check-in nữa. NOTE: giá trị này phải ≤
     * {@code app.booking.late-check-in-threshold-minutes} (mặc định 30) vì
     * scheduler ghi nhận vắng mặt sẽ đánh dấu muộn sau đó.
     */
    @Value("${app.booking.check-in-window-after-start-minutes:15}")
    private int checkInWindowAfterStartMinutes;

    /**
     * Thời gian cho phép chỉnh sửa booking trước khi bắt đầu (giờ).
     * Sau thời gian này, booking chỉ có thể check-in.
     */
    @Value("${app.booking.edit-window-hours:1}")
    private int editWindowHours;

    /**
     * Thời gian trễ check-in tối đa (phút) trước khi bị ghi nhận vắng mặt.
     */
    @Value("${app.booking.late-check-in-threshold-minutes:30}")
    private int lateCheckInThresholdMinutes;

    @Value("${app.frontend.url:http://localhost:3000}")
    private String frontendUrl;

    // ─── BUSINESS RULES ────────────────────────────────────────────────────────
    @Override
    @Transactional
    public VenueBookingResponse createBooking(String email, VenueBookingCreateRequest request) {

        VenueBookingValidator.validateCreateRequest(request);
        VenueBookingValidator.validateTimeRange(request.getStartTime(), request.getEndTime());
        VenueBookingValidator.validateNoOverlap(request.getStartTime(), request.getEndTime(), request.getVenueId(), venueBookingRepository);
        VenueBookingValidator.validateBufferBetweenBookings(request.getStartTime(), request.getEndTime(), request.getVenueId(), venueBookingRepository);

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        // Check if user is blacklisted
        blacklistService.checkNotBlacklisted(user.getId(), "tạo đặt sảnh mới");

        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + request.getVenueId()));

        if (venue.getStatus() != VenueStatus.ACTIVE) {
            throw new BadRequestException("Venue is not available for booking");
        }

        VenueBooking booking = VenueBooking.builder()
                .venue(venue)
                .user(user)
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .eventName(request.getEventName())
                .createdAt(clock.instant())
                .status(VenueBookingStatus.CONFIRMED)
                .checkInStatus(VenueCheckInStatus.NOT_CHECKED_IN)
                .build();

        VenueBooking saved = venueBookingRepository.save(booking);

        // Send confirmation email to user
        sendBookingConfirmationEmail(saved, user, venue);
        // In-app + SSE cho admin — chuông và badge "Quản lý sảnh"
        notifyAdminsNewBookingQuietly(saved);

        return toResponse(saved);
    }

    // ─── READ-ONLY methods cần @Transactional(readOnly = true) để giữ Hibernate
    // session mở khi mapper truy cập venue (LAZY) và venue.images (LAZY) ────────
    @Override
    @Transactional(readOnly = true)
    public List<VenueBookingResponse> getActiveBookings() {
        Instant now = clock.instant();
        return venueBookingRepository.findActiveBookings(now).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional
    public VenueBookingResponse checkoutBooking(String email, Integer bookingId) {
        if (bookingId == null) {
            throw new BadRequestException("Booking id is required");
        }

        VenueBooking booking = venueBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue booking not found with id: " + bookingId));

        // Ensure caller is the owner of the booking
        if (booking.getUser() == null || !booking.getUser().getEmail().equals(email)) {
            throw new AccessDeniedException("You are not allowed to checkout this booking");
        }

        // Booking must be in CONFIRMED state to checkout
        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be checked out");
        }

        // Check-out chỉ hợp lệ sau khi người dùng đã check-in chủ động.
        // Không tự check-in tại đây vì có thể bị lợi dụng để lách cửa sổ check-in
        // và cơ chế tự động đánh dấu vắng mặt.
        if (booking.getCheckInStatus() != VenueCheckInStatus.CHECKED_IN) {
            throw new BadRequestException("Booking must be checked in before checkout");
        }

        Instant now = clock.instant();

        // Check-in có thể thực hiện sớm 30 phút, nhưng check-out chỉ mang
        // nghĩa trả phòng sớm sau khi thời gian sử dụng đã bắt đầu.
        // Chặn nhánh này để không thể check-in sớm rồi nhả lịch trước startTime.
        if (booking.getStartTime() == null) {
            throw new BadRequestException("Booking start time is required");
        }
        if (now.isBefore(booking.getStartTime())) {
            throw new BadRequestException("Checkout is only allowed after the booking start time");
        }

        // Quyền sử dụng kết thúc đúng endTime. Nếu scheduler chưa kịp chạy mà
        // người dùng gọi API sau mốc này, vẫn ghi nhận AUTO tại endTime.
        if (booking.getEndTime() != null && !now.isBefore(booking.getEndTime())) {
            booking.setStatus(VenueBookingStatus.COMPLETED);
            booking.setCheckoutType(VenueCheckoutType.AUTO);
            booking.setCheckedOutAt(booking.getEndTime());
            booking.setCheckoutNote(AUTO_CHECKOUT_NOTE);

            VenueBooking saved = venueBookingRepository.save(booking);
            extensionService.rejectPendingExtensions(bookingId,
                    BookingExtensionService.CASCADE_REASON_AUTO_COMPLETION);

            VenueBookingResponse response = toResponse(saved);
            response.setWarningMessage(AUTO_CHECKOUT_NOTE + " Bạn không bị trừ điểm uy tín.");
            return response;
        }

        // Check if checkout is early
        boolean isEarly = VenueBookingValidator.isCheckoutEarly(booking.getEndTime());
        long earlyMinutes = VenueBookingValidator.getEarlyCheckoutMinutes(booking.getEndTime());

        // Track early checkout info
        if (isEarly && earlyMinutes > 0) {
            booking.setIsEarlyCheckout(true);
            booking.setEarlyCheckoutMinutes((int) earlyMinutes);
        }

        // Mark as completed
        booking.setStatus(VenueBookingStatus.COMPLETED);
        booking.setCheckoutType(VenueCheckoutType.MANUAL);
        booking.setCheckedOutAt(now);
        booking.setCheckoutNote(MANUAL_CHECKOUT_NOTE);

        VenueBooking saved = venueBookingRepository.save(booking);

        // C1 cascade: reject any PENDING extensions when booking is completed
        extensionService.rejectPendingExtensions(bookingId,
                BookingExtensionService.CASCADE_REASON_CHECKOUT);

        VenueBookingResponse response = toResponse(saved);

        // Add early checkout warning if applicable
        if (isEarly && earlyMinutes > 0) {
            response.setIsEarlyCheckout(true);
            response.setEarlyCheckoutMinutes(earlyMinutes);
            response.setWarningMessage("Bạn đã trả phòng sớm " + earlyMinutes
                    + " phút. Phần lịch còn lại đã được giải phóng; "
                    + "booking tiếp theo vẫn phải cách thời điểm trả phòng "
                    + venueBookingProperties.getBufferTimeMinutes() + " phút.");
        }

        return response;
    }

    @Override
    public Page<VenueBookingResponse> getAllBookingSessions(
            VenueBookingStatus status,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new BadRequestException("Page must be >= 0");
        }
        if (size <= 0) {
            throw new BadRequestException("Size must be greater than 0");
        }
        size = Math.min(size, 100);

        Pageable pageable = PageRequest.of(page, size);
        return venueBookingRepository.findAdminSessionsByStartTime(status, pageable)
                .map(this::toResponse);
    }

    // ─── Mới bổ sung (2026-06-08) ─────────────────────────────────────────────

    /**
     * Lấy booking của user hiện tại — phân trang, filter status optional.
     * Sắp xếp theo createdAt DESC (mới nhất lên đầu) — phù hợp UX trang "Đặt Sảnh".
     */
    @Override
    @Transactional(readOnly = true)
    public Page<VenueBookingResponse> getMyBookings(String email, VenueBookingStatus status, int page, int size) {
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Email is required");
        }
        if (size <= 0 || size > 100) {
            throw new BadRequestException("Size must be between 1 and 100");
        }
        if (page < 0) {
            throw new BadRequestException("Page must be >= 0");
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
        );
        Page<VenueBooking> result = venueBookingRepository.findMyBookings(email, status, pageable);
        // Map từng phần tử trong page — Hibernate vẫn giữ session vì @Transactional(readOnly=true)
        return result.map(this::toResponse);
    }

    /**
     * Lấy chi tiết 1 booking.
     * - User thường: chỉ xem được booking của mình
     * - Admin: xem được tất cả
     */
    @Override
    @Transactional(readOnly = true)
    public VenueBookingResponse getBookingById(String email, boolean isAdmin, Integer id) {
        if (id == null) {
            throw new BadRequestException("Booking id is required");
        }

        VenueBooking booking = venueBookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue booking not found with id: " + id));

        // Phân quyền: user thường chỉ xem booking của mình
        if (!isAdmin) {
            if (booking.getUser() == null || !booking.getUser().getEmail().equals(email)) {
                throw new AccessDeniedException("You are not allowed to view this booking");
            }
        }

        return toResponse(booking);
    }

    /**
     * Hủy booking — theo BE spec mục 3.2:
     * 1. Chỉ chủ booking mới được hủy
     * 2. Status phải = CONFIRMED
     * 3. Phải trong vòng {@code cancelWindowHours} (mặc định 2h) kể từ createdAt
     */
    @Override
    @Transactional
    public VenueBookingResponse cancelBooking(String email, Integer id) {
        if (id == null) {
            throw new BadRequestException("Booking id is required");
        }
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Email is required");
        }

        VenueBooking booking = venueBookingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Venue booking not found with id: " + id));

        // 1. Chỉ chủ booking mới được hủy
        if (booking.getUser() == null || !booking.getUser().getEmail().equals(email)) {
            throw new AccessDeniedException("You are not allowed to cancel this booking");
        }

        // 2. Chỉ hủy được khi còn CONFIRMED
        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be cancelled. Current status: " + booking.getStatus());
        }

        // 3. Đã check-in thì không hủy — phòng đang được sử dụng
        if (booking.getCheckInStatus() == VenueCheckInStatus.CHECKED_IN) {
            throw new BadRequestException("Cannot cancel a booking after check-in. Please check out instead.");
        }

        // 4. Phải trong cancel window
        if (booking.getCreatedAt() == null) {
            throw new BadRequestException("Booking has no createdAt timestamp — cannot validate cancel window");
        }
        Instant deadline = booking.getCreatedAt().plusSeconds(cancelWindowHours * 3600L);
        if (clock.instant().isAfter(deadline)) {
            throw new BadRequestException(
                    "Cancel window expired. Bookings can only be cancelled within " +
                            cancelWindowHours + " hour(s) of creation."
            );
        }

        booking.setStatus(VenueBookingStatus.CANCELLED);
        VenueBooking saved = venueBookingRepository.save(booking);

        // C1 cascade: reject any PENDING extensions when booking is cancelled
        extensionService.rejectPendingExtensions(id,
                BookingExtensionService.CASCADE_REASON_CANCEL);

        return toResponse(saved);
    }

    /**
     * Lấy lịch đặt phòng (chỉ status=CONFIRMED) của 1 venue trong [from, to].
     * Trả 404 nếu venue không tồn tại.
     */
    @Override
    @Transactional(readOnly = true)
    public List<VenueBookingResponse> getVenueSchedule(Integer venueId, Instant from, Instant to) {
        if (venueId == null) {
            throw new BadRequestException("Venue id is required");
        }
        if (from == null || to == null) {
            throw new BadRequestException("From and to are required");
        }
        if (!to.isAfter(from)) {
            throw new BadRequestException("'to' must be after 'from'");
        }

        // Verify venue tồn tại — trả 404 thay vì empty list mơ hồ
        if (!venueRepository.existsById(venueId)) {
            throw new ResourceNotFoundException("Venue not found with id: " + venueId);
        }

        return venueBookingRepository.findVenueSchedule(venueId, from, to).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Per-venue schedule with optional status filter (calendar view).
     * Backs {@code GET /api/v1/venue-bookings/{venueId}/schedule}.
     */
    @Override
    @Transactional(readOnly = true)
    public List<VenueBookingResponse> getVenueScheduleByStatuses(
            Integer venueId,
            Instant from,
            Instant to,
            java.util.Collection<VenueBookingStatus> statuses
    ) {
        if (venueId == null) {
            throw new BadRequestException("Venue id is required");
        }
        if (from == null || to == null) {
            throw new BadRequestException("From and to are required");
        }
        if (!to.isAfter(from)) {
            throw new BadRequestException("'to' must be after 'from'");
        }

        if (!venueRepository.existsById(venueId)) {
            throw new ResourceNotFoundException("Venue not found with id: " + venueId);
        }

        java.util.Collection<VenueBookingStatus> safe =
                statuses == null ? java.util.Collections.emptyList() : statuses;
        // Dispatch on empty to avoid a Hibernate 7 parameter-renaming bug that
        // affects two-clause predicates over a single Collection parameter
        // (`:statuses` gets renamed to `:statuses_1` in the second reference).
        java.util.List<VenueBooking> rows = safe.isEmpty()
                ? venueBookingRepository.findVenueScheduleAllStatuses(venueId, from, to)
                : venueBookingRepository.findVenueScheduleByStatuses(venueId, from, to, safe);
        return rows.stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Global calendar: every booking in the time window across all venues,
     * optionally filtered by status. Backs {@code GET /api/v1/venue-bookings/sessions/calendar}.
     */
    @Override
    @Transactional(readOnly = true)
    public List<VenueBookingResponse> getSessionsInRange(
            Instant from,
            Instant to,
            java.util.Collection<VenueBookingStatus> statuses
    ) {
        if (from == null || to == null) {
            throw new BadRequestException("From and to are required");
        }
        if (!to.isAfter(from)) {
            throw new BadRequestException("'to' must be after 'from'");
        }
        java.util.Collection<VenueBookingStatus> safe =
                statuses == null ? java.util.Collections.emptyList() : statuses;
        // See getScheduleInRange for the empty-dispatch rationale.
        java.util.List<VenueBooking> rows = safe.isEmpty()
                ? venueBookingRepository.findSessionsAllStatuses(from, to)
                : venueBookingRepository.findSessionsByStatuses(from, to, safe);
        return rows.stream()
                .map(this::toResponse)
                .toList();
    }

    // ─── MAPPER ────────────────────────────────────────────────────────────────

    /**
     * Convert {@link VenueBooking} entity sang {@link VenueBookingResponse} DTO
     * kèm theo thông tin venue (location, capacity, image, description) để FE
     * hiển thị trực tiếp mà không cần gọi thêm {@code GET /venues/{id}}.
     *
     * <p>Lưu ý: gọi sau khi entity đã được load — {@code venue} và {@code user}
     * được fetch eager trong JPA mapping (VenueBooking.venue là EAGER theo
     * default của Spring Data JPA cho {@code @ManyToOne} không có
     * {@code FetchType.LAZY}).</p>
     */
    private VenueBookingResponse toResponse(VenueBooking booking) {
        Venue venue = booking.getVenue();
        String firstImageUrl = (venue != null && venue.getImages() != null && !venue.getImages().isEmpty())
                ? venue.getImages().get(0).getImageUrl()
                : null;

        return VenueBookingResponse.builder()
                .id(booking.getId())
                .venueId(venue != null ? venue.getId() : null)
                .venueName(venue != null ? venue.getName() : null)
                .email(booking.getUser() != null ? booking.getUser().getEmail() : null)
                .startTime(booking.getStartTime())
                .endTime(booking.getEndTime())
                .eventName(booking.getEventName())  // ← ADD THIS LINE
                .status(booking.getStatus())
                .checkInStatus(booking.getCheckInStatus())
                .checkedInAt(booking.getCheckedInAt())
                .createdAt(booking.getCreatedAt())
                // Venue info enrich
                .venueLocation(venue != null ? venue.getLocation() : null)
                .venueCapacity(venue != null ? venue.getCapacity() : null)
                .venueImageUrl(firstImageUrl)
                .venueDescription(venue != null ? venue.getDescription() : null)
                // Tracking được lưu trên entity nên phải map cho cả list/detail,
                // không chỉ response ngay sau thao tác check-in/check-out.
                .isLateCheckIn(Boolean.TRUE.equals(booking.getIsLateCheckIn()))
                .lateCheckInMinutes(booking.getLateCheckInMinutes() != null
                        ? booking.getLateCheckInMinutes().longValue() : 0L)
                .isEarlyCheckout(Boolean.TRUE.equals(booking.getIsEarlyCheckout()))
                .earlyCheckoutMinutes(booking.getEarlyCheckoutMinutes() != null
                        ? booking.getEarlyCheckoutMinutes().longValue() : 0L)
                .checkoutType(booking.getCheckoutType())
                .checkedOutAt(booking.getCheckedOutAt())
                .checkoutNote(booking.getCheckoutNote())
                .build();
    }

    // ─── Mới bổ sung (2026-06-10) ─────────────────────────────────────────────
    @Override
    @Transactional
    public VenueBookingResponse checkInBooking(String email, Integer bookingId) {
        if (bookingId == null) {
            throw new BadRequestException("Booking id is required");
        }
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Email is required");
        }

        VenueBooking booking = venueBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue booking not found with id: " + bookingId));

        // Only owner can check in
        if (booking.getUser() == null || !booking.getUser().getEmail().equals(email)) {
            throw new AccessDeniedException("You are not allowed to check in this booking");
        }

        // Booking chưa bắt đầu sử dụng tài nguyên: blacklist phát sinh sau khi
        // đặt vẫn phải được kiểm tra lại tại cửa check-in.
        blacklistService.checkNotBlacklisted(booking.getUser().getId(), "check-in và bắt đầu sử dụng sảnh");

        // Only confirmed bookings can be checked in
        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be checked in");
        }

        // Prevent duplicate check-in
        if (booking.getCheckInStatus() == VenueCheckInStatus.CHECKED_IN) {
            throw new BadRequestException("Booking is already checked in");
        }

        // Validate check-in time (must be within allowed window before start)
        VenueBookingValidator.validateCheckInTime(booking.getStartTime(), checkInAdvanceMinutes);

        // Validate post-start check-in window: once startTime + window passes,
        // check-in is no longer accepted (bookings that overshoot this are left
        // for the scheduler ghi nhận vắng mặt to handle at the 30-minute threshold).
        Instant nowInstant = clock.instant();
        Instant postStartCutoff = booking.getStartTime()
                .plus(checkInWindowAfterStartMinutes, ChronoUnit.MINUTES);
        if (nowInstant.isAfter(postStartCutoff)) {
            throw new BadRequestException(
                    "Check-in window has closed. Check-in must happen within "
                            + checkInWindowAfterStartMinutes + " minute(s) after the scheduled start time."
            );
        }

        // Check if check-in is late
        boolean isLate = VenueBookingValidator.isCheckInLate(booking.getStartTime());
        long lateMinutes = VenueBookingValidator.getCheckInDelayMinutes(booking.getStartTime());

        // Track late check-in info
        if (isLate && lateMinutes > 0) {
            booking.setIsLateCheckIn(true);
            booking.setLateCheckInMinutes((int) lateMinutes);
        }

        booking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
        booking.setCheckedInAt(nowInstant);
        VenueBooking saved = venueBookingRepository.save(booking);

        VenueBookingResponse response = toResponse(saved);

        // Add late check-in warning if applicable
        if (isLate && lateMinutes > 0) {
            response.setIsLateCheckIn(true);
            response.setLateCheckInMinutes(lateMinutes);
            response.setWarningMessage("Bạn đã check-in trễ " + lateMinutes + " phút so với giờ bắt đầu sự kiện. " +
                    "Check-in vẫn hợp lệ vì còn trong thời hạn " + checkInWindowAfterStartMinutes +
                    " phút sau giờ bắt đầu.");
        }

        return response;
    }

    @Override
    @Transactional
    public void deleteBooking(Integer bookingId) {
        if (bookingId == null) {
            throw new BadRequestException("Booking id is required");
        }

        VenueBooking booking = venueBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue booking not found with id: " + bookingId));


        venueBookingRepository.delete(booking);
    }



    @Override
    @Transactional(readOnly = true)
    public VenueBookingResponse getActiveBookingByVenueId(Integer venueId) {
        if (venueId == null) {
            throw new BadRequestException("Venue id is required");
        }
        // Theo yêu cầu FE: khi venue không có active booking nào, trả về null
        // (HTTP 200 + data=null) thay vì ném ResourceNotFoundException (HTTP 404).
        // Lý do: endpoint này dùng cho UI "venue detail page" — nếu không có
        // booking active thì vẫn là 1 kết quả hợp lệ, không phải lỗi.
        return venueBookingRepository.findActiveBookingByVenueId(venueId, clock.instant())
                .map(this::toResponse)
                .orElse(null);
    }

    @Override
    @Transactional
    public VenueBookingResponse updateBooking(String email, Integer bookingId, VenueBookingUpdateRequest request) {
        // Fetch booking first
        VenueBooking booking = venueBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue booking not found with id: " + bookingId));

        // Ensure caller is the owner of the booking
        if (booking.getUser() == null || !booking.getUser().getEmail().equals(email)) {
            throw new AccessDeniedException("You are not allowed to update this booking");
        }

        blacklistService.checkNotBlacklisted(booking.getUser().getId(), "chỉnh sửa đặt sảnh");

        // Only CONFIRMED bookings can be updated
        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be updated");
        }

        // Đã check-in thì không sửa — kể cả còn trong cửa sổ 1 tiếng / trước startTime
        if (booking.getCheckInStatus() == VenueCheckInStatus.CHECKED_IN) {
            throw new BadRequestException("Cannot update a booking after check-in. Request an extension if you need more time.");
        }

        // Validate edit window - cannot edit if booking has already started
        Instant now = clock.instant();
        if (now.isAfter(booking.getStartTime())) {
            throw new BadRequestException(
                    "Booking cannot be updated after the start time has passed. " +
                    "You can only check in to the venue."
            );
        }

        // Validate edit window hours (must be within editWindowHours of createdAt).
        // Disable the check by setting editWindowHours = 0 (matches cancelWindow convention).
        if (editWindowHours > 0) {
            if (booking.getCreatedAt() == null) {
                throw new BadRequestException("Booking has no createdAt timestamp — cannot validate edit window");
            }
            Instant editDeadline = booking.getCreatedAt().plusSeconds(editWindowHours * 3600L);
            if (clock.instant().isAfter(editDeadline)) {
                throw new BadRequestException(
                        "Edit window expired. Bookings can only be updated within " +
                                editWindowHours + " hour(s) of creation. Contact admin for changes."
                );
            }
        }

        // Resolve actual values (use existing if not provided)
        Instant newStartTime = request.getStartTime() != null ? request.getStartTime() : booking.getStartTime();
        Instant newEndTime = request.getEndTime() != null ? request.getEndTime() : booking.getEndTime();
        Integer targetVenueId = request.getVenueId() != null ? request.getVenueId() : booking.getVenue().getId();

        // Validate only if time is being changed
        boolean hasTimeChange = request.getStartTime() != null || request.getEndTime() != null;
        if (hasTimeChange) {
            if (request.getStartTime() == null || request.getEndTime() == null) {
                throw new BadRequestException("Both startTime and endTime are required when changing time");
            }
            VenueBookingValidator.validateTimeRange(newStartTime, newEndTime);
        }

        // Validate venue and check for overlaps if time or venue changed
        Venue newVenue;
        if (request.getVenueId() != null && !request.getVenueId().equals(booking.getVenue().getId())) {
            newVenue = venueRepository.findById(request.getVenueId())
                    .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + request.getVenueId()));

            if (newVenue.getStatus() != VenueStatus.ACTIVE) {
                throw new BadRequestException("Venue is not available for booking");
            }
        } else {
            newVenue = booking.getVenue();
        }

        // Check overlaps and buffer if time or venue changed
        if (hasTimeChange || request.getVenueId() != null) {
            VenueBookingValidator.validateNoOverlap(newStartTime, newEndTime, targetVenueId, venueBookingRepository, bookingId);
            VenueBookingValidator.validateBufferBetweenBookings(newStartTime, newEndTime, targetVenueId, venueBookingRepository, bookingId);
        }

        // Apply updates
        booking.setVenue(newVenue);
        booking.setStartTime(newStartTime);
        booking.setEndTime(newEndTime);
        if (request.getEventName() != null && !request.getEventName().isBlank()) {
            booking.setEventName(request.getEventName());
        }

        // Track edit info
        booking.setLastEditedAt(clock.instant());
        booking.setEditCount(booking.getEditCount() != null ? booking.getEditCount() + 1 : 1);

        VenueBooking saved = venueBookingRepository.save(booking);
        return toResponse(saved);
    }

    // ─── Email helpers ─────────────────────────────────────────────────────

    private void sendBookingConfirmationEmail(VenueBooking booking, User user, Venue venue) {
        try {
            Map<String, Object> model = new HashMap<>();
            model.put("greeting", "Xin chào " + (user.getFullName() != null ? user.getFullName() : user.getEmail()) + ",");
            model.put("bookingId", booking.getId());
            model.put("eventName", booking.getEventName() != null ? booking.getEventName() : "—");
            model.put("venueName", venue.getName() != null ? venue.getName() : "—");
            model.put("venueLocation", venue.getLocation() != null ? venue.getLocation() : "—");
            model.put("startTime", formatDateTime(booking.getStartTime()));
            model.put("endTime", formatDateTime(booking.getEndTime()));
            model.put("checkInOpenAt", formatDateTime(booking.getStartTime().atZone(VN_ZONE).minusMinutes(checkInAdvanceMinutes).toInstant()));
            model.put("checkInCloseAt", formatDateTime(booking.getStartTime().atZone(VN_ZONE).plusMinutes(checkInWindowAfterStartMinutes).toInstant()));
            model.put("bookingStatus", "Đã xác nhận");
            model.put("createdAt", formatDateTime(booking.getCreatedAt()));
            model.put("actionUrl", frontendUrl + "/user/bookings");
            model.put("supportEmail", "campus-fm-support@fpt.edu.vn");

            emailService.sendVenueBookingEmail(
                    VenueEmailType.USER_BOOKING_CONFIRMED,
                    user.getEmail(),
                    model
            );
        } catch (Exception e) {
            log.error("[Email] sendBookingConfirmationEmail failed for booking {}: {}",
                    booking.getId(), e.getMessage());
        }
    }

    /** Thông báo admin không được làm fail tạo booking. */
    private void notifyAdminsNewBookingQuietly(VenueBooking booking) {
        try {
            venueInAppNotificationService.notifyAdminsNewBooking(booking);
        } catch (Exception e) {
            log.error("[InApp] notifyAdminsNewBooking failed for booking {}: {}",
                    booking.getId(), e.getMessage());
        }
    }

    private String formatDateTime(Instant instant) {
        return instant.atZone(VN_ZONE).format(DATE_TIME_FORMATTER);
    }
}

