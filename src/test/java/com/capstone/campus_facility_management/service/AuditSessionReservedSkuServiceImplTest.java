package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.AuditScope;
import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.CompleteAuditSessionRequest;
import com.capstone.campus_facility_management.dto.response.AuditSessionBorrowExplanationResponse;
import com.capstone.campus_facility_management.entity.AuditSession;
import com.capstone.campus_facility_management.entity.AuditSessionItem;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.repository.AuditSessionItemRepository;
import com.capstone.campus_facility_management.repository.AuditSessionRepository;
import com.capstone.campus_facility_management.repository.AuditSessionScanRepository;
import com.capstone.campus_facility_management.repository.BorrowDetailSkuRepository;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.EquipmentAuditRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.ImportBatchRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.service.implement.AuditSessionServiceImpl;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditSessionReservedSkuServiceImplTest {

    @Mock private AuditSessionRepository sessionRepository;
    @Mock private AuditSessionItemRepository itemRepository;
    @Mock private EquipmentRepository equipmentRepository;
    @Mock private EquipmentSkuRepository skuRepository;
    @Mock private ImportBatchRepository importBatchRepository;
    @Mock private EquipmentAuditRepository auditRepository;
    @Mock private UserRepository userRepository;
    @Mock private BorrowRequestDetailRepository borrowRequestDetailRepository;
    @Mock private BorrowDetailSkuRepository borrowDetailSkuRepository;
    @Mock private EquipmentSkuLogService skuLogService;
    @Mock private AuditSessionScanRepository scanRepository;

    @InjectMocks
    private AuditSessionServiceImpl service;

    @Test
    void buildBySerialItems_requiresReservedScan_andOnlyAutoConfirmsBorrowed() {
        UUID sessionId = UUID.randomUUID();
        Equipment equipment = Equipment.builder().name("Máy chiếu").build();
        equipment.setId(UUID.randomUUID());

        EquipmentSku available = sku(equipment, "SKU-AVAILABLE", SkuStatus.AVAILABLE);
        EquipmentSku reserved = sku(equipment, "SKU-RESERVED", SkuStatus.RESERVED);
        EquipmentSku borrowed = sku(equipment, "SKU-BORROWED", SkuStatus.BORROWED);
        when(skuRepository.findByEquipmentIdAndStatusIn(any(UUID.class), anyList()))
                .thenReturn(List.of(available, reserved, borrowed));

        List<AuditSessionItem> items = ReflectionTestUtils.invokeMethod(
                service, "buildBySerialItems", sessionId, equipment);
        Map<String, AuditSessionItem> byCode = items.stream()
                .collect(Collectors.toMap(AuditSessionItem::getSkuCode, Function.identity()));

        assertFalse(byCode.get("SKU-AVAILABLE").isAutoConfirmed());
        assertNull(byCode.get("SKU-AVAILABLE").getIsFound());
        assertFalse(byCode.get("SKU-RESERVED").isAutoConfirmed());
        assertNull(byCode.get("SKU-RESERVED").getIsFound());
        assertTrue(byCode.get("SKU-BORROWED").isAutoConfirmed());
        assertEquals(Boolean.TRUE, byCode.get("SKU-BORROWED").getIsFound());
    }

    @Test
    void snapshotValidation_acceptsReservedAsStillInsideWarehouse() {
        Equipment equipment = Equipment.builder().name("Máy chiếu").build();
        equipment.setId(UUID.randomUUID());
        EquipmentSku reserved = sku(equipment, "SKU-RESERVED", SkuStatus.RESERVED);
        AuditSessionItem item = serialItem(UUID.randomUUID(), equipment.getId(), reserved, false, null);
        when(skuRepository.findAllById(any())).thenReturn(List.of(reserved));

        List<String> conflicts = new ArrayList<>();
        ReflectionTestUtils.invokeMethod(
                service, "validateSerialSnapshotStillCurrent", List.of(item), conflicts);

        assertTrue(conflicts.isEmpty());
    }

    @Test
    void completingSession_rejectsMissingReservedSkuEvenWhenSubmittedAsLost() {
        UUID sessionId = UUID.randomUUID();
        Equipment equipment = Equipment.builder().name("Máy chiếu").build();
        equipment.setId(UUID.randomUUID());
        EquipmentSku reserved = sku(equipment, "SKU-RESERVED", SkuStatus.RESERVED);
        AuditSessionItem item = serialItem(sessionId, equipment.getId(), reserved, false, null);
        when(itemRepository.findAllBySessionId(sessionId)).thenReturn(List.of(item));
        when(skuRepository.findAllById(any())).thenReturn(List.of(reserved));

        CompleteAuditSessionRequest request = new CompleteAuditSessionRequest();
        request.setConfirmedLostSkuCodes(List.of("SKU-RESERVED"));

        BadRequestException exception = assertThrows(BadRequestException.class,
                () -> ReflectionTestUtils.invokeMethod(
                        service, "validateConfirmedMissingSkuCodes", sessionId, request));

        assertTrue(exception.getMessage().contains("SKU đang RESERVED nhưng chưa được quét"));
        assertTrue(exception.getMessage().contains("SKU-RESERVED"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void exportScanTemplate_listsBorrowerForBorrowedSerial_andKeepsReservedScannable()
            throws IOException {
        UUID sessionId = UUID.randomUUID();
        Equipment television = Equipment.builder().name("TV Samsung 65 inch").build();
        television.setId(UUID.randomUUID());

        EquipmentSku borrowed = sku(television, "TV-BORROWED-001", SkuStatus.BORROWED);
        EquipmentSku reserved = sku(television, "TV-RESERVED-002", SkuStatus.RESERVED);
        AuditSessionItem borrowedItem = serialItem(
                sessionId, television.getId(), borrowed, true, true);
        AuditSessionItem reservedItem = serialItem(
                sessionId, television.getId(), reserved, false, null);

        User borrower = User.builder()
                .fullName("Nguyễn Văn A")
                .email("borrower@campus.edu.vn")
                .passwordHash("test")
                .role("user")
                .build();
        borrower.setId(UUID.randomUUID());

        OffsetDateTime borrowAt = OffsetDateTime.parse("2026-08-29T08:00:00+07:00");
        OffsetDateTime returnAt = OffsetDateTime.parse("2026-08-30T17:00:00+07:00");
        BorrowRequest request = BorrowRequest.builder()
                .requesterId(borrower.getId())
                .status(BorrowStatus.BORROWED)
                .eventPurpose("Hội thảo")
                .expectedBorrowDate(borrowAt)
                .expectedReturnDate(returnAt)
                .build();
        request.setId(UUID.fromString("12345678-1234-1234-1234-123456789abc"));
        request.setCreatedAt(borrowAt.minusDays(1));

        BorrowRequestDetail detail = BorrowRequestDetail.builder()
                .borrowRequest(request)
                .equipment(television)
                .requestedQuantity(1)
                .outstandingQuantity(1)
                .confirmedByAdmin(true)
                .handoverConfirmedByAdmin(true)
                .build();
        BorrowDetailSku assignment = BorrowDetailSku.builder()
                .borrowRequestDetail(detail)
                .equipmentSku(borrowed)
                .build();

        AuditSession session = AuditSession.builder()
                .id(sessionId)
                .name("Kiểm kê TV tháng 8")
                .scope(AuditScope.BY_SERIAL)
                .createdBy(UUID.randomUUID())
                .build();
        when(sessionRepository.findById(sessionId)).thenReturn(java.util.Optional.of(session));
        when(itemRepository.findAllBySessionId(sessionId))
                .thenReturn(List.of(borrowedItem, reservedItem));
        when(equipmentRepository.findAllById(any())).thenReturn(List.of(television));
        when(borrowDetailSkuRepository.findActiveBorrowedAssignmentsBySkuIds(anySet(), anyList()))
                .thenReturn(List.of(assignment));
        when(userRepository.findAllById(any())).thenReturn(List.of(borrower));

        List<?> serialContexts = ReflectionTestUtils.invokeMethod(
                service, "getSerialAuditContexts", sessionId);
        Map<UUID, List<AuditSessionBorrowExplanationResponse>> explanations =
                ReflectionTestUtils.invokeMethod(
                        service,
                        "buildBorrowExplanations",
                        java.util.Set.of(television.getId()),
                        serialContexts);
        AuditSessionBorrowExplanationResponse apiExplanation =
                explanations.get(television.getId()).getFirst();
        assertEquals(borrowed.getId(), apiExplanation.getSkuId());
        assertEquals("TV-BORROWED-001", apiExplanation.getSkuCode());
        assertEquals(borrower.getId(), apiExplanation.getRequesterId());

        byte[] workbookBytes = service.exportScanTemplate(sessionId);
        assertTrue(Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(
                service,
                "isScanInputHeader",
                "Mã đã quét *")));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(workbookBytes))) {
            assertEquals("Mã đã quét *",
                    workbook.getSheet("Scan input").getRow(0).getCell(0).getStringCellValue());
            assertEquals("Hướng dẫn sử dụng template kiểm kê",
                    workbook.getSheet("Hướng dẫn").getRow(0).getCell(0).getStringCellValue());
            Sheet serialSheet = workbook.getSheet("Expected serials");
            assertEquals("Mã đơn mượn", serialSheet.getRow(0).getCell(5).getStringCellValue());
            assertEquals("Người đang giữ", serialSheet.getRow(0).getCell(6).getStringCellValue());
            assertEquals("Hạn trả", serialSheet.getRow(0).getCell(10).getStringCellValue());

            Map<String, Row> rowsBySku = List.of(serialSheet.getRow(1), serialSheet.getRow(2)).stream()
                    .collect(Collectors.toMap(
                            row -> row.getCell(0).getStringCellValue(),
                            Function.identity()));
            Row borrowedRow = rowsBySku.get("TV-BORROWED-001");
            assertEquals("BORROWED_OUTSIDE_WAREHOUSE",
                    borrowedRow.getCell(2).getStringCellValue());
            assertEquals("NO", borrowedRow.getCell(3).getStringCellValue());
            assertEquals("#12345678", borrowedRow.getCell(5).getStringCellValue());
            assertEquals("Nguyễn Văn A", borrowedRow.getCell(6).getStringCellValue());
            assertEquals("borrower@campus.edu.vn", borrowedRow.getCell(7).getStringCellValue());
            assertEquals("BORROWED", borrowedRow.getCell(8).getStringCellValue());
            assertEquals("29/08/2026 08:00", borrowedRow.getCell(9).getStringCellValue());
            assertEquals("30/08/2026 17:00", borrowedRow.getCell(10).getStringCellValue());

            Row reservedRow = rowsBySku.get("TV-RESERVED-002");
            assertEquals("YES", reservedRow.getCell(3).getStringCellValue());
            assertEquals("Cần scan barcode SKU khi kiểm kê.",
                    reservedRow.getCell(4).getStringCellValue());
        }
    }

    private EquipmentSku sku(Equipment equipment, String code, SkuStatus status) {
        EquipmentSku sku = EquipmentSku.builder()
                .equipment(equipment)
                .skuCode(code)
                .status(status)
                .build();
        sku.setId(UUID.randomUUID());
        return sku;
    }

    private AuditSessionItem serialItem(
            UUID sessionId,
            UUID equipmentId,
            EquipmentSku sku,
            boolean autoConfirmed,
            Boolean found
    ) {
        return AuditSessionItem.builder()
                .sessionId(sessionId)
                .equipmentId(equipmentId)
                .skuId(sku.getId())
                .skuCode(sku.getSkuCode())
                .isAutoConfirmed(autoConfirmed)
                .isFound(found)
                .build();
    }
}
