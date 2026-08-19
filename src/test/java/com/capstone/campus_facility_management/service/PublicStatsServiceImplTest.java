package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.PublicStatsResponse;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.VenueBookingRepository;
import com.capstone.campus_facility_management.repository.VenueRepository;
import com.capstone.campus_facility_management.service.implement.PublicStatsServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PublicStatsServiceImplTest {

    @Mock private EquipmentRepository equipmentRepository;
    @Mock private VenueRepository venueRepository;
    @Mock private UserRepository userRepository;
    @Mock private BorrowRequestRepository borrowRequestRepository;
    @Mock private VenueBookingRepository venueBookingRepository;

    private PublicStatsServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new PublicStatsServiceImpl(
                equipmentRepository, venueRepository, userRepository,
                borrowRequestRepository, venueBookingRepository);
    }

    private void stubCounts(long equipments, long venues, long lecturers,
                            long borrowRequests, long venueBookings) {
        when(equipmentRepository.countByDeletedAtIsNull()).thenReturn(equipments);
        when(venueRepository.countNotArchived()).thenReturn(venues);
        when(userRepository.countActiveLecturers()).thenReturn(lecturers);
        when(borrowRequestRepository.countCreatedSince(any(OffsetDateTime.class))).thenReturn(borrowRequests);
        when(venueBookingRepository.countCreatedSince(any(Instant.class))).thenReturn(venueBookings);
    }

    @Test
    @DisplayName("Trả đúng số đếm từ repository, yêu cầu = mượn thiết bị + đặt sảnh")
    void returnsCountsFromRepositories() {
        stubCounts(12, 7, 45, 30, 12);

        PublicStatsResponse stats = service.getPublicStats();

        assertEquals(12, stats.getEquipmentTypes());
        assertEquals(7, stats.getVenues());
        assertEquals(45, stats.getLecturers());
        assertEquals(42, stats.getRequestsLast30Days(), "30 đơn mượn + 12 đơn đặt sảnh");
    }

    @Test
    @DisplayName("Hệ thống rỗng vẫn trả 0 chứ không lỗi")
    void handlesEmptySystem() {
        stubCounts(0, 0, 0, 0, 0);

        PublicStatsResponse stats = service.getPublicStats();

        assertEquals(0, stats.getEquipmentTypes());
        assertEquals(0, stats.getVenues());
        assertEquals(0, stats.getLecturers());
        assertEquals(0, stats.getRequestsLast30Days());
    }

    @Test
    @DisplayName("Mốc thời gian đếm đơn là 30 ngày trước và hai kiểu thời gian trỏ cùng thời điểm")
    void countsWithin30DayWindow() {
        stubCounts(1, 1, 1, 1, 1);
        Instant before = Instant.now();

        service.getPublicStats();

        ArgumentCaptor<OffsetDateTime> borrowSince = ArgumentCaptor.forClass(OffsetDateTime.class);
        ArgumentCaptor<Instant> bookingSince = ArgumentCaptor.forClass(Instant.class);
        verify(borrowRequestRepository).countCreatedSince(borrowSince.capture());
        verify(venueBookingRepository).countCreatedSince(bookingSince.capture());

        Instant expected = before.minus(Duration.ofDays(30));
        // Cho phép lệch vài giây vì service tự gọi Instant.now() bên trong.
        long deltaSeconds = Duration.between(expected, bookingSince.getValue()).abs().toSeconds();
        assertTrue(deltaSeconds < 10, "Mốc đặt sảnh phải là ~30 ngày trước, lệch " + deltaSeconds + "s");
        assertEquals(bookingSince.getValue(), borrowSince.getValue().toInstant(),
                "Hai kiểu thời gian phải trỏ về cùng một thời điểm");
    }

    @Test
    @DisplayName("Lượt gọi thứ hai lấy từ cache, không đụng lại database")
    void secondCallHitsCache() {
        stubCounts(5, 3, 20, 8, 4);

        PublicStatsResponse first = service.getPublicStats();
        PublicStatsResponse second = service.getPublicStats();

        assertSame(first, second, "Cache phải trả về đúng object đã dựng lần đầu");
        verify(equipmentRepository, times(1)).countByDeletedAtIsNull();
        verify(venueRepository, times(1)).countNotArchived();
        verify(userRepository, times(1)).countActiveLecturers();
        verify(borrowRequestRepository, times(1)).countCreatedSince(any(OffsetDateTime.class));
        verify(venueBookingRepository, times(1)).countCreatedSince(any(Instant.class));
    }
}
