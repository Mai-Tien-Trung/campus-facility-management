package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.VenueBookingStatus;
import com.capstone.campus_facility_management.common.enums.VenueCheckInStatus;
import com.capstone.campus_facility_management.common.enums.VenueStatus;
import com.capstone.campus_facility_management.dto.request.VenueBookingCreateRequest;
import com.capstone.campus_facility_management.dto.response.VenueBookingResponse;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.Venue;
import com.capstone.campus_facility_management.entity.VenueBooking;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.VenueBookingService;
import com.capstone.campus_facility_management.utils.Validators.VenueBookingValidator;
import com.capstone.campus_facility_management.dto.request.VenueBookingUpdateRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.springframework.data.jpa.domain.AbstractPersistable_.id;

@Service
@RequiredArgsConstructor
public class VenueBookingServiceImpl implements VenueBookingService {

    private final VenueBookingRepository venueBookingRepository;
    private final VenueRepository venueRepository;
    private final UserRepository userRepository;

    /**
     * Cửa sổ hủy booking (giờ) — BE spec mục 3.2.
     * Sau khoảng này, booking không thể tự hủy mà phải liên hệ admin.
     */
    @Value("${app.booking.cancel-window-hours:2}")
    private int cancelWindowHours;

    // ─── BUSINESS RULES ────────────────────────────────────────────────────────
    @Override
    @Transactional
    public VenueBookingResponse createBooking(String email, VenueBookingCreateRequest request) {
        if (request == null) {
            throw new BadRequestException("Booking request is required");
        }
        if (request.getVenueId() == null) {
            throw new BadRequestException("Venue id is required");
        }
        if (request.getStartTime() == null || request.getEndTime() == null) {
            throw new BadRequestException("Start time and end time are required");
        }

        Instant now = Instant.now();
        if (request.getStartTime().isBefore(now)) {
            throw new BadRequestException("Booking start time cannot be in the past");
        }
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new BadRequestException("End time must be after start time");
        }

        Venue venue = venueRepository.findById(request.getVenueId())
                .orElseThrow(() -> new ResourceNotFoundException("Venue not found with id: " + request.getVenueId()));

        if (venue.getStatus() != VenueStatus.ACTIVE) {
            throw new BadRequestException("Venue is not available for booking");
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + email));

        // ─── BUSINESS RULE 1: Validate booking is within operating hours (6AM - 6PM) ───
        if (!VenueBookingValidator.isWithinOperatingHours(request.getStartTime(), request.getEndTime(), "Asia/Ho_Chi_Minh")) {
            throw new BadRequestException(
                    "Booking must be within operating hours (6:00 AM - 6:00 PM). " +
                            "Requested: " + request.getStartTime() + " to " + request.getEndTime()
            );
        }

        // ─── Check for overlapping bookings ───
        boolean hasConflict = venueBookingRepository.existsOverlappingBooking(
                venue.getId(),
                request.getStartTime(),
                request.getEndTime()
        );

        if (hasConflict) {
            throw new ConflictException("Venue is already booked for the selected time");
        }

        // ─── BUSINESS RULE 2: Validate buffer time (15+ minutes) between sessions ─── [debugging]
        List<VenueBooking> nearbyBookings = venueBookingRepository.findBookingsNearTimeSlot(
                venue.getId(),
                request.getStartTime().minusSeconds(20 * 60),
                request.getEndTime().plusSeconds(20 * 60)
        );

        for (VenueBooking booking : nearbyBookings) {
            // Check buffer BEFORE this booking (previous booking's end time to this booking's start time)
            if (booking.getEndTime().isBefore(request.getStartTime())) {
                long minutesBuffer = VenueBookingValidator.calculateMinutesBetween(booking.getEndTime(), request.getStartTime());
                if (minutesBuffer < VenueBookingValidator.getBufferTimeMinutes()) {
                    throw new ConflictException(
                            "Insufficient buffer time before booking. Minimum " +
                                    VenueBookingValidator.getBufferTimeMinutes() + " minutes required. " +
                                    "Available: " + minutesBuffer + " minutes."
                    );
                }
            }
            // Check buffer AFTER this booking (this booking's end time to next booking's start time)
            else if (booking.getStartTime().isAfter(request.getEndTime())) {
                long minutesBuffer = VenueBookingValidator.calculateMinutesBetween(request.getEndTime(), booking.getStartTime());
                if (minutesBuffer < VenueBookingValidator.getBufferTimeMinutes()) {
                    throw new ConflictException(
                            "Insufficient buffer time after booking. Minimum " +
                                    VenueBookingValidator.getBufferTimeMinutes() + " minutes required. " +
                                    "Available: " + minutesBuffer + " minutes."
                    );
                }
            }
        }

        VenueBooking booking = VenueBooking.builder()
                .venue(venue)
                .user(user)
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .eventName(request.getEventName())  // ← ADD THIS LINE
                .status(VenueBookingStatus.CONFIRMED)
                .checkInStatus(VenueCheckInStatus.NOT_CHECKED_IN)
                .build();

        VenueBooking saved = venueBookingRepository.save(booking);
        return toResponse(saved);
    }

    // ─── READ-ONLY methods cần @Transactional(readOnly = true) để giữ Hibernate
    // session mở khi mapper truy cập venue (LAZY) và venue.images (LAZY) ────────
    @Override
    @Transactional(readOnly = true)
    public List<VenueBookingResponse> getActiveBookings() {
        Instant now = Instant.now();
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

        // Mark as completed and set check-in status to CHECKED_IN (if not already)
        booking.setStatus(VenueBookingStatus.COMPLETED);
        if (booking.getCheckInStatus() == null || booking.getCheckInStatus() == VenueCheckInStatus.NOT_CHECKED_IN) {
            booking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
        }

        VenueBooking saved = venueBookingRepository.save(booking);
        return toResponse(saved);
    }

    @Override
    public Page<VenueBookingResponse> getAllBookingSessions(
            VenueBookingStatus status,
            int page,
            int size
    ) {
        size = Math.min(size, 100);

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Page<VenueBooking> bookings;

        if (status != null) {
            bookings = venueBookingRepository.findByStatus(status, pageable);
        } else {
            bookings = venueBookingRepository.findAll(pageable);
        }

        return bookings.map(this::toResponse);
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

        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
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

        // 3. Phải trong cancel window
        if (booking.getCreatedAt() == null) {
            throw new BadRequestException("Booking has no createdAt timestamp — cannot validate cancel window");
        }
        Instant deadline = booking.getCreatedAt().plusSeconds(cancelWindowHours * 3600L);
        if (Instant.now().isAfter(deadline)) {
            throw new BadRequestException(
                    "Cancel window expired. Bookings can only be cancelled within " +
                            cancelWindowHours + " hours of creation."
            );
        }

        booking.setStatus(VenueBookingStatus.CANCELLED);
        VenueBooking saved = venueBookingRepository.save(booking);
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
                .createdAt(booking.getCreatedAt())
                // Venue info enrich
                .venueLocation(venue != null ? venue.getLocation() : null)
                .venueCapacity(venue != null ? venue.getCapacity() : null)
                .venueImageUrl(firstImageUrl)
                .venueDescription(venue != null ? venue.getDescription() : null)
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

        // Only confirmed bookings can be checked in
        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be checked in");
        }

        // Prevent duplicate check-in
        if (booking.getCheckInStatus() == VenueCheckInStatus.CHECKED_IN) {
            throw new BadRequestException("Booking is already checked in");
        }

        booking.setCheckInStatus(VenueCheckInStatus.CHECKED_IN);
        VenueBooking saved = venueBookingRepository.save(booking);

        return toResponse(saved);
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
        return venueBookingRepository.findActiveBookingByVenueId(venueId, Instant.now())
                .map(this::toResponse)
                .orElse(null);
    }

    @Override
    @Transactional
    public VenueBookingResponse updateBooking(String email, Integer bookingId, VenueBookingUpdateRequest request) {
        if (bookingId == null) {
            throw new BadRequestException("Booking id is required");
        }
        if (request == null) {
            throw new BadRequestException("Booking request is required");
        }
        if (email == null || email.isBlank()) {
            throw new BadRequestException("Email is required");
        }

        VenueBooking booking = venueBookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Venue booking not found with id: " + bookingId));

        // Ensure caller is the owner of the booking
        if (booking.getUser() == null || !booking.getUser().getEmail().equals(email)) {
            throw new AccessDeniedException("You are not allowed to update this booking");
        }

        // Only CONFIRMED bookings can be updated
        if (booking.getStatus() != VenueBookingStatus.CONFIRMED) {
            throw new BadRequestException("Only confirmed bookings can be updated");
        }

        // Validate new times if provided
        Instant newStartTime = request.getStartTime() != null ? request.getStartTime() : booking.getStartTime();
        Instant newEndTime = request.getEndTime() != null ? request.getEndTime() : booking.getEndTime();

        // Basic validation
        Instant now = Instant.now();
        if (newStartTime.isBefore(now)) {
            throw new BadRequestException("Booking start time cannot be in the past");
        }
        if (!newEndTime.isAfter(newStartTime)) {
            throw new BadRequestException("End time must be after start time");
        }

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

        // ─── BUSINESS RULE 1: Validate booking is within operating hours (6AM - 6PM) ───
        if (!VenueBookingValidator.isWithinOperatingHours(newStartTime, newEndTime, "Asia/Ho_Chi_Minh")) {
            throw new BadRequestException(
                    "Booking must be within operating hours (6:00 AM - 6:00 PM). " +
                            "Requested: " + newStartTime + " to " + newEndTime
            );
        }

        // ─── Check for overlapping bookings (excluding current booking) ───
        List<VenueBooking> conflictingBookings = venueBookingRepository.findAll().stream()
                .filter(b -> !b.getId().equals(bookingId)) // Exclude current booking
                .filter(b -> b.getVenue().getId().equals(newVenue.getId()))
                .filter(b -> b.getStatus() != VenueBookingStatus.CANCELLED)
                .filter(b -> !(b.getEndTime().isBefore(newStartTime) || b.getStartTime().isAfter(newEndTime)))
                .toList();

        if (!conflictingBookings.isEmpty()) {
            throw new ConflictException("Venue is already booked for the selected time");
        }

        // ─── BUSINESS RULE 2: Validate buffer time (15+ minutes) between sessions ───
        List<VenueBooking> nearbyBookings = venueBookingRepository.findAll().stream()
                .filter(b -> !b.getId().equals(bookingId)) // Exclude current booking
                .filter(b -> b.getVenue().getId().equals(newVenue.getId()))
                .filter(b -> b.getStatus() != VenueBookingStatus.CANCELLED)
                .filter(b -> b.getEndTime().isAfter(newStartTime.minusSeconds(20 * 60))
                        && b.getStartTime().isBefore(newEndTime.plusSeconds(20 * 60)))
                .toList();

        for (VenueBooking otherBooking : nearbyBookings) {
            if (otherBooking.getEndTime().isBefore(newStartTime)) {
                long minutesBuffer = VenueBookingValidator.calculateMinutesBetween(otherBooking.getEndTime(), newStartTime);
                if (minutesBuffer < VenueBookingValidator.getBufferTimeMinutes()) {
                    throw new ConflictException(
                            "Insufficient buffer time before booking. Minimum " +
                                    VenueBookingValidator.getBufferTimeMinutes() + " minutes required. " +
                                    "Available: " + minutesBuffer + " minutes."
                    );
                }
            } else if (otherBooking.getStartTime().isAfter(newEndTime)) {
                long minutesBuffer = VenueBookingValidator.calculateMinutesBetween(newEndTime, otherBooking.getStartTime());
                if (minutesBuffer < VenueBookingValidator.getBufferTimeMinutes()) {
                    throw new ConflictException(
                            "Insufficient buffer time after booking. Minimum " +
                                    VenueBookingValidator.getBufferTimeMinutes() + " minutes required. " +
                                    "Available: " + minutesBuffer + " minutes."
                    );
                }
            }
        }

        // Update booking fields
        booking.setVenue(newVenue);
        booking.setStartTime(newStartTime);
        booking.setEndTime(newEndTime);
        if (request.getEventName() != null && !request.getEventName().isBlank()) {
            booking.setEventName(request.getEventName());
        }

        VenueBooking saved = venueBookingRepository.save(booking);
        return toResponse(saved);
    }

}

