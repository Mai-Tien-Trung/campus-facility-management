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
import com.capstone.campus_facility_management.service.implement.BorrowInventoryHelper;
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
    @Mock private BorrowRequestHistoryService borrowRequestHistoryService;
    @Mock private BorrowInventoryHelper inventoryHelper;
    @Mock private UserBlacklistService blacklistService;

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
                timing, borrowNotificationService, borrowRequestHistoryService,
                inventoryHelper, blacklistService);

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
        when(inventoryHelper.usableCapacity(any(Equipment.class))).thenAnswer(inv -> {
            Equipment eq = inv.getArgument(0);
            return eq.getTotalQuantity();
        });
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

    /**
     * Biên thời gian: PENDING bắt đầu đúng phút extension kết thúc.
     *
     * <p>Trường hợp: extension đến 8:00 27/6, PENDING bắt đầu lúc 8:00 27/6.
     * Thiết bị không thể vừa được trả vừa được nhận trong cùng một phút →
     * phải yêu cầu admin quyết định (IN_CONFLICT), không được tự duyệt.</p>
     */
    @Test
    void conflict_whenPendingStartsAtExactExtensionEndMinute() {
        // Extension sẽ kết thúc tại đúng phút này
        OffsetDateTime extensionEnd = OffsetDateTime.now().plusDays(4).truncatedTo(java.time.temporal.ChronoUnit.MINUTES);

        // PENDING bắt đầu đúng phút đó (biên chạm)
        BorrowRequest pendingRequest = BorrowRequest.builder()
                .requesterId(UUID.randomUUID())
                .status(BorrowStatus.PENDING)
                .eventPurpose("Sự kiện khác")
                .expectedBorrowDate(extensionEnd)           // ← bắt đầu đúng khi extension kết thúc
                .expectedReturnDate(extensionEnd.plusDays(2))
                .details(new ArrayList<>())
                .build();
        pendingRequest.setId(UUID.randomUUID());

        BorrowRequestDetail pendingLine = BorrowRequestDetail.builder()
                .borrowRequest(pendingRequest)
                .equipment(equipment)
                .requestedQuantity(5)                      // vượt capacity khi cộng với myQty
                .confirmedByAdmin(false)
                .build();
        pendingLine.setId(UUID.randomUUID());

        // newReturnDate = extensionEnd (đúng phút bắt đầu của PENDING)
        BorrowExtensionRequestDto request = BorrowExtensionRequestDto.builder()
                .newReturnDate(extensionEnd)
                .reason("Test biên thời gian")
                .build();

        stubOverlap(List.of(pendingLine));

        BorrowExtensionResponse res = service.submitExtension(borrowId, userId, request);

        // Không được tự duyệt — phải là IN_CONFLICT
        assertNotEquals(ExtensionStatus.APPROVED, res.getStatus(),
                "Extension không được tự duyệt khi PENDING bắt đầu đúng phút extension kết thúc");
        assertEquals(ExtensionStatus.IN_CONFLICT, res.getStatus());
        verify(conflictRepository).save(any(BorrowScheduleConflict.class));
    }

    /**
     * Trường hợp ngược lại: PENDING bắt đầu SAU phút extension kết thúc → không xung đột.
     */
    @Test
    void approve_whenPendingStartsAfterExtensionEnd() {
        OffsetDateTime extensionEnd = OffsetDateTime.now().plusDays(4).truncatedTo(java.time.temporal.ChronoUnit.MINUTES);

        BorrowRequest laterRequest = BorrowRequest.builder()
                .requesterId(UUID.randomUUID())
                .status(BorrowStatus.PENDING)
                .eventPurpose("Sự kiện sau")
                .expectedBorrowDate(extensionEnd.plusMinutes(1)) // ← bắt đầu sau extension 1 phút
                .expectedReturnDate(extensionEnd.plusDays(2))
                .details(new ArrayList<>())
                .build();
        laterRequest.setId(UUID.randomUUID());

        BorrowExtensionRequestDto request = BorrowExtensionRequestDto.builder()
                .newReturnDate(extensionEnd)
                .reason("Test không xung đột")
                .build();

        // Query thực tế sẽ không trả về laterRequest vì nó bắt đầu sau windowEnd.
        // Trong unit test, stub trả về empty (mô phỏng query đúng).
        stubOverlap(List.of());

        BorrowExtensionResponse res = service.submitExtension(borrowId, userId, request);

        assertEquals(ExtensionStatus.APPROVED, res.getStatus());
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
