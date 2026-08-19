package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.response.PublicStatsResponse;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.PublicStatsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

@Service
@RequiredArgsConstructor
@Slf4j
public class PublicStatsServiceImpl implements PublicStatsService {

    /** Cửa sổ tính "yêu cầu gần đây" — khớp với nhãn "Yêu cầu 30 ngày" ở FE. */
    private static final Duration RECENT_WINDOW = Duration.ofDays(30);

    /**
     * Endpoint này permitAll nên bất kỳ ai cũng gọi được, kể cả bot quét trang.
     * 5 câu COUNT mỗi lượt truy cập là lãng phí vì số liệu gần như không đổi
     * trong vài phút, nên cache lại trong bộ nhớ tiến trình.
     */
    private static final Duration CACHE_TTL = Duration.ofMinutes(5);

    private final EquipmentRepository equipmentRepository;
    private final VenueRepository venueRepository;
    private final UserRepository userRepository;
    private final BorrowRequestRepository borrowRequestRepository;
    private final VenueBookingRepository venueBookingRepository;

    /**
     * AtomicReference thay vì hai biến rời: đọc một phát ra cả số liệu lẫn thời
     * điểm chụp, tránh trường hợp thread khác ghi xen giữa hai lần đọc và ta lấy
     * nhầm số cũ với timestamp mới.
     */
    private final AtomicReference<CachedStats> cache = new AtomicReference<>(null);

    @Override
    @Transactional(readOnly = true)
    public PublicStatsResponse getPublicStats() {
        CachedStats cached = cache.get();
        Instant now = Instant.now();

        if (cached != null && Duration.between(cached.capturedAt(), now).compareTo(CACHE_TTL) < 0) {
            return cached.stats();
        }

        Instant since = now.minus(RECENT_WINDOW);
        OffsetDateTime sinceOffset = since.atOffset(ZoneOffset.UTC);

        // Hai bảng đơn dùng kiểu thời gian khác nhau (BorrowRequest kế thừa
        // BaseEntity dùng OffsetDateTime, VenueBooking dùng Instant) nên phải
        // truyền hai kiểu mốc, cùng trỏ về một thời điểm.
        long requests = borrowRequestRepository.countCreatedSince(sinceOffset)
                + venueBookingRepository.countCreatedSince(since);

        PublicStatsResponse stats = PublicStatsResponse.builder()
                .equipmentTypes(equipmentRepository.countByDeletedAtIsNull())
                .venues(venueRepository.countNotArchived())
                .lecturers(userRepository.countActiveLecturers())
                .requestsLast30Days(requests)
                .build();

        cache.set(new CachedStats(stats, now));
        return stats;
    }

    /** Ảnh chụp số liệu kèm thời điểm chụp để biết còn hạn hay không. */
    private record CachedStats(PublicStatsResponse stats, Instant capturedAt) {
    }
}
