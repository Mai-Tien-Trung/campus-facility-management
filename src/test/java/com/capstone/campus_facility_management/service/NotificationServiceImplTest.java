package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.NotificationResponse;
import com.capstone.campus_facility_management.entity.InAppNotification;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository;
import com.capstone.campus_facility_management.repository.BookingExtensionRequestRepository.ExtensionBookingIdView;
import com.capstone.campus_facility_management.repository.InAppNotificationRepository;
import com.capstone.campus_facility_management.service.implement.NotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock
    private InAppNotificationRepository notificationRepository;

    @Mock
    private BookingExtensionRequestRepository extensionRepository;

    private NotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new NotificationServiceImpl(notificationRepository, extensionRepository);
    }

    @Test
    @DisplayName("Đếm chưa đọc theo type sảnh hợp lệ")
    void countsUnreadVenueTypes() {
        UUID userId = UUID.randomUUID();
        when(notificationRepository.countByUserIdAndReadFalseAndTypeIn(
                eq(userId), eq(List.of("NEW_VENUE_BOOKING"))))
                .thenReturn(2L);

        assertEquals(2L, service.getUnreadCountByTypes(userId, List.of("NEW_VENUE_BOOKING")));
    }

    @Test
    @DisplayName("Ack type sảnh — không đụng thông báo mượn")
    void marksOnlyAckableVenueTypes() {
        UUID userId = UUID.randomUUID();
        when(notificationRepository.markReadForUserAndTypes(
                eq(userId), eq(List.of("NEW_VENUE_BOOKING"))))
                .thenReturn(3);

        assertEquals(3, service.markReadByTypes(userId, List.of("NEW_VENUE_BOOKING")));
        verify(notificationRepository).markReadForUserAndTypes(
                userId, List.of("NEW_VENUE_BOOKING"));
    }

    @Test
    @DisplayName("Type mượn không được ack qua endpoint sảnh")
    void rejectsBorrowType() {
        UUID userId = UUID.randomUUID();

        assertThrows(BadRequestException.class,
                () -> service.markReadByTypes(userId, List.of("NEW_BORROW_REQUEST")));
        verifyNoInteractions(notificationRepository);
    }

    @Test
    @DisplayName("Danh sách type rỗng bị từ chối")
    void rejectsEmptyTypes() {
        UUID userId = UUID.randomUUID();

        assertThrows(BadRequestException.class,
                () -> service.markReadByTypes(userId, List.of()));
        verifyNoInteractions(notificationRepository);
    }

    @Test
    @DisplayName("Đọc danh sách — gắn bookingId từ UUID gia hạn")
    void enrichesBookingIdFromExtensionRef() {
        UUID userId = UUID.randomUUID();
        UUID extId = UUID.randomUUID();
        InAppNotification row = InAppNotification.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .type("VENUE_EXTENSION_APPROVED")
                .title("Yêu cầu gia hạn sảnh đã được duyệt")
                .body("Đã duyệt")
                .refId(extId)
                .read(false)
                .createdAt(OffsetDateTime.parse("2026-08-30T10:00:00Z"))
                .build();
        when(notificationRepository.findByUserIdOrderByCreatedAtDesc(eq(userId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(row)));

        ExtensionBookingIdView view = mock(ExtensionBookingIdView.class);
        when(view.getId()).thenReturn(extId);
        when(view.getBookingId()).thenReturn(37);
        when(extensionRepository.findBookingIdsByExtensionIds(eq(List.of(extId))))
                .thenReturn(List.of(view));

        Page<NotificationResponse> page = service.getMyNotifications(userId, Pageable.unpaged());

        assertEquals(1, page.getContent().size());
        assertEquals(37, page.getContent().get(0).getBookingId());
        assertEquals(extId, page.getContent().get(0).getReferenceId());
    }
}
