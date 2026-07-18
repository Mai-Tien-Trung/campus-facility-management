package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.config.BorrowTimingProperties;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowExtensionRequestDto;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowExtensionResponse;
import com.capstone.campus_facility_management.entity.BorrowExtensionBlocker;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest;
import com.capstone.campus_facility_management.entity.BorrowExtensionRequest.ExtensionStatus;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowScheduleConflict;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.BorrowExtensionBlockerRepository;
import com.capstone.campus_facility_management.repository.BorrowExtensionRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.repository.BorrowScheduleConflictRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.implement.BorrowExtensionServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BorrowExtensionServiceImplTest {

    @Mock private BorrowExtensionRepository extensionRepository;
    @Mock private BorrowExtensionBlockerRepository blockerRepository;
    @Mock private BorrowScheduleConflictRepository conflictRepository;
    @Mock private BorrowRequestRepository borrowRequestRepository;
    @Mock private BorrowRequestDetailRepository detailRepository;
    @Mock private UserRepository userRepository;
    @Mock private BorrowNotificationService borrowNotificationService;

    private BorrowExtensionServiceImpl service;

    private UUID userId;
    private UUID borrowId;
    private Equipment equipment;
    private BorrowRequest borrow;

    @BeforeEach
    void setUp() {
        BorrowTimingProperties timing = new BorrowTimingProperties();
        service = new BorrowExtensionServiceImpl(
                extensionRepository, blockerRepository, conflictRepository,
                borrowRequestRepository, detailRepository, userRepository,
                timing, borrowNotificationService);

        userId = UUID.randomUUID();
        borrowId = UUID.randomUUID();

        equipment = Equipment.builder()
                .name("Máy chiếu")
                .managementType(ManagementType.BY_QUANTITY)
                .totalQuantity(5)
                .availableQuantity(3)
                .build();
        equipment.setId(UUID.randomUUID());

        borrow = borrowedRequest(borrowId, userId, equipment, 1);

        when(borrowRequestRepository.findById(borrowId)).thenReturn(Optional.of(borrow));
        when(extensionRepository.existsOpenByBorrowRequestId(borrowId)).thenReturn(false);
        when(extensionRepository.save(any())).thenAnswer(inv -> {
            BorrowExtensionRequest e = inv.getArgument(0);
            if (e.getId() == null) e.setId(UUID.randomUUID());
            return e;
        });
        when(userRepository.findById(any())).thenReturn(Optional.empty());
        when(blockerRepository.findByExtensionId(any())).thenReturn(List.of());
        when(conflictRepository.findByExtensionIdAndStatus(any(), any())).thenReturn(Optional.empty());
    }

    // ── Fixtures ────────────────────────────────────────────────────────────

    private BorrowRequest borrowedRequest(UUID id, UUID requester, Equipment eq, int qty) {
        BorrowRequest r = BorrowRequest.builder()
                .requesterId(requester)
                .status(BorrowStatus.BORROWED)
                .eventPurpose("Sự kiện A")
                .expectedBorrowDate(OffsetDateTime.now().minusDays(1))
                .expectedReturnDate(OffsetDateTime.now().plusDays(2))
                .details(new ArrayList<>())
                .build();
        r.setId(id);
        BorrowRequestDetail d = BorrowRequestDetail.builder()
                .borrowRequest(r)
                .equipment(eq)
                .requestedQuantity(qty)
                .confirmedByAdmin(true)
                .build();
        d.setId(UUID.randomUUID());
        r.getDetails().add(d);
        return r;
    }

    private BorrowRequestDetail overlappingLine(BorrowStatus status, int qty, boolean confirmed) {
        BorrowRequest r = BorrowRequest.builder()
                .requesterId(UUID.randomUUID())
                .status(status)
                .eventPurpose("Sự kiện khác")
                .expectedBorrowDate(OffsetDateTime.now().plusDays(2))
                .expectedReturnDate(OffsetDateTime.now().plusDays(4))
                .details(new ArrayList<>())
                .build();
        r.setId(UUID.randomUUID());
        BorrowRequestDetail d = BorrowRequestDetail.builder()
                .borrowRequest(r)
                .equipment(equipment)
                .requestedQuantity(qty)
                .confirmedByAdmin(confirmed)
                .build();
        d.setId(UUID.randomUUID());
        return d;
    }

    private BorrowExtensionRequestDto dto() {
        return BorrowExtensionRequestDto.builder()
                .newReturnDate(OffsetDateTime.now().plusDays(4))
                .reason("Cần thêm thời gian")
                .build();
    }

    private void stubOverlap(List<BorrowRequestDetail> lines) {
        when(detailRepository.findOverlappingLinesForExtension(any(), any(), any(), anyList(), any()))
                .thenReturn(lines);
    }

    // ── Tests ───────────────────────────────────────────────────────────────

    @Test
    void autoApprove_whenNoOverlap() {
        stubOverlap(List.of());
        BorrowExtensionRequestDto request = dto();
        OffsetDateTime originalReturn = borrow.getExpectedReturnDate();

        BorrowExtensionResponse res = service.submitExtension(borrowId, userId, request);

        assertEquals(ExtensionStatus.APPROVED, res.getStatus());
        assertTrue(borrow.getExpectedReturnDate().isAfter(originalReturn));
        assertEquals(request.getNewReturnDate().withSecond(0).withNano(0),
                borrow.getExpectedReturnDate().withSecond(0).withNano(0));
        verify(borrowRequestRepository).save(borrow);
    }

    @Test
    void rejectHard_whenApprovedOverlapExceedsCapacity() {
        stubOverlap(List.of(overlappingLine(BorrowStatus.APPROVED, 5, true)));

        BorrowExtensionResponse res = service.submitExtension(borrowId, userId, dto());

        assertEquals(ExtensionStatus.REJECTED, res.getStatus());
        assertNotNull(res.getRejectReason());
        verify(conflictRepository, never()).save(any());
    }

    @Test
    void waitDraft_whenOnlyDraftOverlap() {
        stubOverlap(List.of(overlappingLine(BorrowStatus.DRAFT, 5, false)));

        BorrowExtensionResponse res = service.submitExtension(borrowId, userId, dto());

        assertEquals(ExtensionStatus.PENDING, res.getStatus());
        verify(blockerRepository, atLeastOnce()).save(any(BorrowExtensionBlocker.class));
        verify(conflictRepository, never()).save(any());
    }

    @Test
    void conflict_whenPendingOverlap() {
        stubOverlap(List.of(overlappingLine(BorrowStatus.PENDING, 5, false)));

        BorrowExtensionResponse res = service.submitExtension(borrowId, userId, dto());

        assertEquals(ExtensionStatus.IN_CONFLICT, res.getStatus());
        verify(conflictRepository).save(any(BorrowScheduleConflict.class));
    }

    @Test
    void reject_whenBorrowNotBorrowed() {
        borrow.setStatus(BorrowStatus.APPROVED);

        assertThrows(BadRequestException.class,
                () -> service.submitExtension(borrowId, userId, dto()));
    }

    @Test
    void reject_whenSubmitPastDeadline() {
        // return date only 1h away → inside the 24h submit-before window
        borrow.setExpectedReturnDate(OffsetDateTime.now().plusHours(1));

        assertThrows(BadRequestException.class,
                () -> service.submitExtension(borrowId, userId, dto()));
    }

    @Test
    void reject_whenExistingOpenExtension() {
        when(extensionRepository.existsOpenByBorrowRequestId(borrowId)).thenReturn(true);

        assertThrows(BadRequestException.class,
                () -> service.submitExtension(borrowId, userId, dto()));
    }
}
