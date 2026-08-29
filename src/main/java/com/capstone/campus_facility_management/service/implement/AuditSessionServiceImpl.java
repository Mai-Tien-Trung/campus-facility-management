package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.*;
import com.capstone.campus_facility_management.dto.request.CancelAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.CompleteAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.CreateAuditSessionRequest;
import com.capstone.campus_facility_management.dto.request.ScanSkuRequest;
import com.capstone.campus_facility_management.dto.request.UpdateItemQuantityRequest;
import com.capstone.campus_facility_management.dto.response.AuditSessionDetailResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionBatchBreakdownResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionBorrowExplanationResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionEquipmentReportResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionItemResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionReportResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionBatchScanSummaryResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionEquipmentScanSummaryResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionScanResultResponse;
import com.capstone.campus_facility_management.dto.response.AuditSessionScanSummaryResponse;
import com.capstone.campus_facility_management.entity.*;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.*;
import com.capstone.campus_facility_management.repository.projection.SessionStatsProjection;
import com.capstone.campus_facility_management.service.AuditSessionService;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import com.capstone.campus_facility_management.utils.ExcelTemplateGuideBuilder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditSessionServiceImpl implements AuditSessionService {

    private static final List<SkuStatus> SERIAL_AUDIT_SCOPE_STATUSES = List.of(
            SkuStatus.AVAILABLE,
            SkuStatus.BORROWED,
            SkuStatus.RESERVED
    );
    private static final List<BorrowStatus> ACTIVE_OUTSIDE_BORROW_STATUSES = List.of(
            BorrowStatus.APPROVED,
            BorrowStatus.BORROWED,
            BorrowStatus.OVERDUE,
            BorrowStatus.RETURNING
    );
    private static final DateTimeFormatter AUDIT_EXCEL_DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final AuditSessionRepository sessionRepository;
    private final AuditSessionItemRepository itemRepository;
    private final EquipmentRepository equipmentRepository;
    private final EquipmentSkuRepository skuRepository;
    private final ImportBatchRepository importBatchRepository;
    private final EquipmentAuditRepository auditRepository;
    private final UserRepository userRepository;
    private final BorrowRequestDetailRepository borrowRequestDetailRepository;
    private final BorrowDetailSkuRepository borrowDetailSkuRepository;
    private final EquipmentSkuLogService skuLogService;
    private final AuditSessionScanRepository scanRepository;

    // ────────────────────────────────────────────────────────────────────────
    // A1 — Tạo phiếu + Pre-populate items
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionResponse createSession(CreateAuditSessionRequest request) {
        List<UUID> requestedEquipmentIds = normalizeRequestedEquipmentIds(request);
        validateCreateFilters(request);
        assertNoOpenSession();

        UUID createdBy = getCurrentUserId();

        // 1. Tạo phiếu
        AuditSession session = AuditSession.builder()
                .name(request.getName())
                .notes(request.getNotes())
                .scope(request.getScope())
                .createdBy(createdBy)
                .build();
        session = sessionRepository.save(session);

        // 2. Query equipment theo scope
        List<Equipment> equipments = queryEquipmentByScope(request, requestedEquipmentIds);

        // Guard: không có thiết bị nào phù hợp scope
        if (equipments.isEmpty()) {
            throw new BadRequestException(
                    "Không có thiết bị nào trong kho phù hợp với scope: " + request.getScope());
        }

        // 3. Pre-populate items
        List<AuditSessionItem> items = new ArrayList<>();
        for (Equipment equipment : equipments) {
            if (equipment.getManagementType() == ManagementType.BY_QUANTITY) {
                items.addAll(buildByQuantityItems(session.getId(), equipment));
            } else {
                items.addAll(buildBySerialItems(session.getId(), equipment));
            }
        }
        if (items.isEmpty()) {
            throw new BadRequestException(
                    "Không có tồn kho cần kiểm trong scope: " + request.getScope());
        }
        itemRepository.saveAll(items);

        log.info("Tạo phiếu kiểm kê: sessionId={}, scope={}, totalItems={}",
                session.getId(), request.getScope(), items.size());

        return toSessionResponse(session);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A2 — Danh sách phiếu kiểm kê
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public Page<AuditSessionResponse> getAllSessions(Pageable pageable) {
        // Strip sort — ordering cố định trong @Query
        PageRequest unsorted = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
        return sessionRepository.findAllOrderByCreatedAtDesc(unsorted)
                .map(this::toSessionResponse);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A3 — Chi tiết phiếu
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public AuditSessionDetailResponse getSessionDetail(UUID sessionId) {
        AuditSession session = getSessionOrThrow(sessionId);
        List<AuditSessionItem> allItems = itemRepository.findAllBySessionId(sessionId);

        // Fix 4: Build nameCache trước — 1 query lấy tên tất cả equipment,
        // thay vì query DB mỗi item trong vòng lặp (N queries).
        Set<UUID> equipmentIds = allItems.stream()
                .map(AuditSessionItem::getEquipmentId)
                .collect(Collectors.toSet());
        Map<UUID, String> nameCache = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        Set<UUID> batchIds = allItems.stream()
                .map(AuditSessionItem::getBatchId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> batchCodeCache = importBatchRepository.findAllById(batchIds).stream()
                .collect(Collectors.toMap(ImportBatch::getId, ImportBatch::getBatchCode));

        // Phân nhóm: BY_SERIAL (skuId != null) | BY_QUANTITY (skuId == null)
        Map<Boolean, List<AuditSessionItem>> grouped = allItems.stream()
                .collect(Collectors.partitioningBy(i -> i.getSkuId() != null));

        List<AuditSessionItemResponse> bySerialItems = grouped.get(true).stream()
                .map(i -> toItemResponse(i, false, nameCache, batchCodeCache))
                .toList();

        List<AuditSessionItemResponse> byQuantityItems = grouped.get(false).stream()
                .map(i -> toItemResponse(i, false, nameCache, batchCodeCache))
                .toList();

        return AuditSessionDetailResponse.builder()
                .session(toSessionResponse(session))
                .bySerialItems(bySerialItems)
                .byQuantityItems(byQuantityItems)
                .build();
    }

    // ────────────────────────────────────────────────────────────────────────
    // A4 — Quét barcode SKU
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionItemResponse scanSku(UUID sessionId, ScanSkuRequest request) {
        AuditSession session = getSessionOrThrow(sessionId);
        assertInProgress(session);

        AuditSessionItem item = itemRepository
                .findBySessionIdAndSkuCode(sessionId, request.getSkuCode())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU '" + request.getSkuCode() + "' không thuộc phiếu kiểm kê này."));

        // Chỉ SKU đã bàn giao (BORROWED) mới được auto-confirm vì đang ở ngoài kho.
        // RESERVED vẫn còn trong kho nên được tạo thành item bắt buộc quét.
        if (item.isAutoConfirmed()) {
            log.info("Scan SKU {} — isAutoConfirmed, bỏ qua", request.getSkuCode());
            return toItemResponse(item, true); // alreadyConfirmed = true
        }

        item.setIsFound(true);
        itemRepository.save(item);

        log.info("Scan SKU {} — is_found = true", request.getSkuCode());
        return toItemResponse(item, false);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A5 — Cập nhật số lượng BY_QUANTITY
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionItemResponse updateItemQuantity(UUID sessionId, UUID itemId,
                                                       UpdateItemQuantityRequest request) {
        AuditSession session = getSessionOrThrow(sessionId);
        assertInProgress(session);

        AuditSessionItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Item không tồn tại: " + itemId));

        if (!item.getSessionId().equals(sessionId)) {
            throw new BadRequestException("Item không thuộc phiếu kiểm kê này.");
        }
        if (item.getSkuId() != null) {
            throw new BadRequestException("Item này là BY_SERIAL — dùng API scan để cập nhật.");
        }

        // null = xóa số đã nhập (bỏ qua khi complete)
        item.setCountedQuantity(request.getCountedQuantity());
        itemRepository.save(item);

        log.info("Update quantity: itemId={}, countedQuantity={}", itemId, request.getCountedQuantity());
        return toItemResponse(item, false);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A6 — Export template scan mã kiểm kê
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public byte[] exportScanTemplate(UUID sessionId) {
        AuditSession session = getSessionOrThrow(sessionId);
        List<SerialAuditContext> serialContexts = getSerialAuditContexts(sessionId);
        List<QuantityAuditContext> quantityContexts = getQuantityAuditContexts(sessionId);
        List<BatchAuditContext> legacyBatchContexts = getBatchAuditContexts(sessionId);
        List<BatchAuditContext> labelContexts = getQuantityLabelContexts(quantityContexts, legacyBatchContexts);
        Map<UUID, AuditSessionBorrowExplanationResponse> serialBorrowExplanations =
                loadSerialBorrowExplanations(serialContexts);
        if (serialContexts.isEmpty() && labelContexts.isEmpty()) {
            throw new BadRequestException("Phiếu kiểm kê không có dữ liệu để tạo template scan.");
        }

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            CellStyle dataStyle = workbook.createCellStyle();
            dataStyle.setBorderBottom(BorderStyle.THIN);
            dataStyle.setBorderTop(BorderStyle.THIN);
            dataStyle.setBorderLeft(BorderStyle.THIN);
            dataStyle.setBorderRight(BorderStyle.THIN);

            Sheet scanSheet = workbook.createSheet("Scan input");
            Row scanHeader = scanSheet.createRow(0);
            setCell(scanHeader, 0, "Mã đã quét *", headerStyle);
            setCell(scanHeader, 1, "Ghi chú", headerStyle);
            scanSheet.createFreezePane(0, 1);
            scanSheet.autoSizeColumn(0);
            scanSheet.autoSizeColumn(1);

            if (!serialContexts.isEmpty()) {
                Sheet serialSheet = workbook.createSheet("Expected serials");
                String[] serialHeaders = {
                        "Mã SKU",
                        "Tên thiết bị",
                        "Trạng thái kiểm kê",
                        "Cần scan",
                        "Ghi chú",
                        "Mã đơn mượn",
                        "Người đang giữ",
                        "Email người mượn",
                        "Trạng thái đơn",
                        "Ngày mượn dự kiến",
                        "Hạn trả"
                };
                Row serialHeader = serialSheet.createRow(0);
                for (int i = 0; i < serialHeaders.length; i++) {
                    setCell(serialHeader, i, serialHeaders[i], headerStyle);
                }

                List<SerialAuditContext> sortedSerials = serialContexts.stream()
                        .sorted(Comparator
                                .comparing((SerialAuditContext context) -> context.equipment().getName())
                                .thenComparing(SerialAuditContext::scanCode,
                                        Comparator.nullsLast(String::compareTo)))
                        .toList();
                int serialRowIndex = 1;
                for (SerialAuditContext context : sortedSerials) {
                    AuditSessionBorrowExplanationResponse borrow =
                            serialBorrowExplanations.get(context.item().getSkuId());
                    Row row = serialSheet.createRow(serialRowIndex++);
                    setCell(row, 0, context.scanCode(), dataStyle);
                    setCell(row, 1, context.equipment().getName(), dataStyle);
                    setCell(row, 2,
                            context.requiredToScan() ? "PENDING_SCAN" : "BORROWED_OUTSIDE_WAREHOUSE",
                            dataStyle);
                    setCell(row, 3, context.requiredToScan() ? "YES" : "NO", dataStyle);
                    setCell(row, 4,
                            context.requiredToScan()
                                    ? "Cần scan barcode SKU khi kiểm kê."
                                    : borrow != null && borrow.getRequestId() != null
                                            ? "Đang ngoài kho theo đơn mượn; không cần scan tại kho."
                                            : "SKU đang BORROWED nhưng không tìm thấy đơn mượn đang hiệu lực; cần đối soát dữ liệu.",
                            dataStyle);
                    setCell(row, 5, borrow != null ? borrow.getRequestCode() : null, dataStyle);
                    setCell(row, 6, borrow != null ? borrow.getRequesterName() : null, dataStyle);
                    setCell(row, 7, borrow != null ? borrow.getRequesterEmail() : null, dataStyle);
                    setCell(row, 8,
                            borrow != null && borrow.getStatus() != null
                                    ? borrow.getStatus().name()
                                    : null,
                            dataStyle);
                    setCell(row, 9,
                            borrow != null ? formatAuditExcelDateTime(borrow.getExpectedBorrowDate()) : null,
                            dataStyle);
                    setCell(row, 10,
                            borrow != null ? formatAuditExcelDateTime(borrow.getExpectedReturnDate()) : null,
                            dataStyle);
                }
                serialSheet.createFreezePane(0, 1);
                for (int i = 0; i < serialHeaders.length; i++) {
                    serialSheet.autoSizeColumn(i);
                }
            }

            if (!labelContexts.isEmpty()) {
                Sheet expectedSheet = workbook.createSheet("Reference labels");
                String[] expectedHeaders = {
                        "Mã tem",
                        "Mã lô",
                        "STT trong lô",
                        "Tên thiết bị",
                        "Số lượng cần có trong kho",
                        "Số lượng tem của lô"
                };
                Row expectedHeader = expectedSheet.createRow(0);
                for (int i = 0; i < expectedHeaders.length; i++) {
                    setCell(expectedHeader, i, expectedHeaders[i], headerStyle);
                }

                int rowIndex = 1;
                for (BatchAuditContext context : labelContexts) {
                    for (int sequence = 1; sequence <= context.batch().getQuantity(); sequence++) {
                        Row row = expectedSheet.createRow(rowIndex++);
                        String labelNo = context.formatLabelNo(sequence);
                        setCell(row, 0, context.labelCode(sequence), dataStyle);
                        setCell(row, 1, context.batch().getBatchCode(), dataStyle);
                        setCell(row, 2, labelNo, dataStyle);
                        setCell(row, 3, context.equipment().getName(), dataStyle);
                        setCell(row, 4, context.item().getSystemQuantity(), dataStyle);
                        setCell(row, 5, context.batch().getQuantity(), dataStyle);
                    }
                }
                expectedSheet.createFreezePane(0, 1);
                for (int i = 0; i < expectedHeaders.length; i++) {
                    expectedSheet.autoSizeColumn(i);
                }
            }

            String[][] guideRows = {
                    {"Quy ước dấu *", "Chỉ cột Mã đã quét * bắt buộc khi nhập dữ liệu scan."},
                    {"Bước 1", "Mở sheet Scan input."},
                    {"Bước 2", "Đặt con trỏ vào ô A2."},
                    {"Bước 3", "Scan liên tục mã SKU BY_SERIAL hoặc mã tem lô BY_QUANTITY vào cột Mã đã quét *."},
                    {"Bước 4", "Không sửa các sheet Expected serials / Reference labels."},
                    {"Thiết bị đang mượn", "Trong Expected serials, SKU BORROWED không cần scan tại kho; các cột đơn mượn cho biết người đang giữ và hạn trả."},
                    {"Lưu ý trạng thái", "BORROWED_OUTSIDE_WAREHOUSE chỉ giải thích thiết bị vắng mặt theo đơn mượn, không phải xác nhận kiểm tra vật lý thiết bị."},
                    {"Thiết bị theo số lượng", "Với BY_QUANTITY, mã tem lô dùng để đếm và tham khảo lô; kết luận chính thức theo tổng số lượng thiết bị trong kho."},
                    {"Hoàn tất", "Lưu file và import lại vào hệ thống."}
            };
            ExcelTemplateGuideBuilder.createGuideSheet(
                    workbook,
                    "Hướng dẫn sử dụng template kiểm kê",
                    guideRows);

            workbook.write(out);
            log.info("Exported scan template for session [{}] - {}", session.getId(), session.getName());
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Failed to generate scan template", e);
            throw new RuntimeException("Không thể tạo file Excel kiểm kê mã scan: " + e.getMessage(), e);
        }
    }

    // ────────────────────────────────────────────────────────────────────────
    // A7 — Import file scan mã kiểm kê
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionScanSummaryResponse importBatchLabelScans(UUID sessionId, MultipartFile file) {
        AuditSession session = getSessionOrThrow(sessionId);
        assertInProgress(session);

        List<SerialAuditContext> serialContexts = getSerialAuditContexts(sessionId);
        List<QuantityAuditContext> quantityContexts = getQuantityAuditContexts(sessionId);
        List<BatchAuditContext> legacyBatchContexts = getBatchAuditContexts(sessionId);
        List<BatchAuditContext> labelContexts = getQuantityLabelContexts(quantityContexts, legacyBatchContexts);
        if (serialContexts.isEmpty() && labelContexts.isEmpty()) {
            throw new BadRequestException("Phiếu kiểm kê không có dữ liệu để import mã scan.");
        }

        List<String> scannedCodes = readScannedLabelCodes(file);
        if (scannedCodes.isEmpty()) {
            throw new BadRequestException("File import không có mã scan kiểm kê nào ở cột đầu tiên.");
        }

        UUID scannedBy = getCurrentUserId();
        scanRepository.deleteByAuditSessionId(sessionId);
        scanRepository.flush();
        resetSerialScanState(serialContexts);

        Map<String, SerialAuditContext> contextBySkuCode = serialContexts.stream()
                .filter(context -> context.scanCode() != null && !context.scanCode().isBlank())
                .collect(Collectors.toMap(
                        context -> normalizeScanCode(context.scanCode()),
                        context -> context,
                        (first, ignored) -> first));
        Map<String, BatchAuditContext> contextByBatchCode = labelContexts.stream()
                .collect(Collectors.toMap(
                        context -> normalizeScanCode(context.batch().getBatchCode()),
                        context -> context,
                        (first, ignored) -> first));
        List<String> batchCodesByLengthDesc = contextByBatchCode.keySet().stream()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();

        List<AuditSessionScan> scans = new ArrayList<>();
        Set<String> validSkuCodes = new HashSet<>();
        Map<UUID, Set<String>> validLabelsByItem = new HashMap<>();

        for (String rawCode : scannedCodes) {
            ScanClassification classification = classifyScanCode(
                    sessionId,
                    rawCode,
                    contextBySkuCode,
                    batchCodesByLengthDesc,
                    contextByBatchCode,
                    scannedBy,
                    validSkuCodes,
                    validLabelsByItem
            );
            scans.add(classification.scan());
        }

        for (SerialAuditContext context : serialContexts) {
            if (!context.requiredToScan()) {
                continue;
            }
            String skuCode = normalizeScanCode(context.scanCode());
            if (!validSkuCodes.contains(skuCode)) {
                scans.add(buildScan(
                        sessionId,
                        context.item(),
                        context.equipment().getId(),
                        null,
                        context.scanCode(),
                        AuditScanResult.MISSING,
                        scannedBy
                ));
                context.item().setIsFound(false);
            }
        }
        if (!serialContexts.isEmpty()) {
            itemRepository.saveAll(serialContexts.stream()
                    .map(SerialAuditContext::item)
                    .toList());
        }

        for (BatchAuditContext context : legacyBatchContexts) {
            Set<String> validLabels = validLabelsByItem.getOrDefault(context.item().getId(), Set.of());
            for (int sequence = 1; sequence <= context.batch().getQuantity(); sequence++) {
                String expectedCode = context.labelCode(sequence);
                if (!validLabels.contains(normalizeScanCode(expectedCode))) {
                    scans.add(buildScan(
                            sessionId,
                            context.item(),
                            context.equipment().getId(),
                            context.formatLabelNo(sequence),
                            expectedCode,
                            AuditScanResult.MISSING,
                            scannedBy
                    ));
                }
            }

            AuditSessionItem item = context.item();
            item.setCountedQuantity(validLabels.size());
            itemRepository.save(item);
        }

        for (QuantityAuditContext context : quantityContexts) {
            Set<String> validLabels = validLabelsByItem.getOrDefault(context.item().getId(), Set.of());
            AuditSessionItem item = context.item();
            item.setCountedQuantity(validLabels.size());
            itemRepository.save(item);
        }

        scanRepository.saveAll(scans);
        log.info("Imported audit scan codes: sessionId={}, scannedRows={}, totalResults={}",
                sessionId, scannedCodes.size(), scans.size());

        return buildScanSummary(
                sessionId,
                serialContexts,
                quantityContexts,
                legacyBatchContexts,
                scanRepository.findByAuditSessionId(sessionId));
    }

    @Override
    @Transactional(readOnly = true)
    public AuditSessionScanSummaryResponse getScanSummary(UUID sessionId) {
        getSessionOrThrow(sessionId);
        List<QuantityAuditContext> quantityContexts = getQuantityAuditContexts(sessionId);
        List<BatchAuditContext> legacyBatchContexts = getBatchAuditContexts(sessionId);
        return buildScanSummary(
                sessionId,
                getSerialAuditContexts(sessionId),
                quantityContexts,
                legacyBatchContexts,
                scanRepository.findByAuditSessionId(sessionId));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<AuditSessionScanResultResponse> getScanResults(
            UUID sessionId,
            AuditScanResult status,
            Pageable pageable
    ) {
        getSessionOrThrow(sessionId);
        Page<AuditSessionScan> page = status == null
                ? scanRepository.findByAuditSessionId(sessionId, pageable)
                : scanRepository.findByAuditSessionIdAndScanResult(sessionId, status, pageable);

        Set<UUID> equipmentIds = page.getContent().stream()
                .map(AuditSessionScan::getEquipmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> equipmentNameCache = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        return page.map(scan -> toScanResultResponse(scan, equipmentNameCache));
    }

    @Override
    @Transactional(readOnly = true)
    public AuditSessionReportResponse getAuditReport(UUID sessionId) {
        AuditSession session = getSessionOrThrow(sessionId);
        List<SerialAuditContext> serialContexts = getSerialAuditContexts(sessionId);
        List<QuantityAuditContext> quantityContexts = getQuantityAuditContexts(sessionId);
        List<BatchAuditContext> legacyBatchContexts = getBatchAuditContexts(sessionId);
        List<AuditSessionScan> scans = scanRepository.findByAuditSessionId(sessionId);

        AuditSessionScanSummaryResponse scanSummary = buildScanSummary(
                sessionId,
                serialContexts,
                quantityContexts,
                legacyBatchContexts,
                scans);
        List<AuditSessionEquipmentReportResponse> equipmentReports = buildEquipmentReports(
                scanSummary.getEquipments(),
                scans,
                serialContexts);

        int totalExpectedQuantity = equipmentReports.stream()
                .map(AuditSessionEquipmentReportResponse::getExpectedInWarehouse)
                .filter(Objects::nonNull)
                .reduce(0, Integer::sum);
        boolean allCounted = equipmentReports.stream()
                .allMatch(report -> report.getCountedQuantity() != null);
        Integer totalCountedQuantity = allCounted
                ? equipmentReports.stream()
                        .map(AuditSessionEquipmentReportResponse::getCountedQuantity)
                        .reduce(0, Integer::sum)
                : null;
        Integer totalVariance = totalCountedQuantity == null
                ? null
                : totalCountedQuantity - totalExpectedQuantity;

        return AuditSessionReportResponse.builder()
                .sessionId(sessionId)
                .session(toSessionResponse(session))
                .generatedAt(OffsetDateTime.now())
                .totalEquipments(equipmentReports.size())
                .matchedEquipmentCount(countEquipmentStatus(equipmentReports, "MATCHED"))
                .shortageEquipmentCount(countEquipmentStatus(equipmentReports, "SHORTAGE"))
                .surplusEquipmentCount(countEquipmentStatus(equipmentReports, "SURPLUS"))
                .reviewEquipmentCount(countEquipmentStatus(equipmentReports, "NEEDS_REVIEW"))
                .notImportedEquipmentCount(countEquipmentStatus(equipmentReports, "NOT_IMPORTED"))
                .totalExpectedQuantity(totalExpectedQuantity)
                .totalCountedQuantity(totalCountedQuantity)
                .totalVariance(totalVariance)
                .scanIssueCount(countReportScanIssues(scanSummary))
                .scanSummary(scanSummary)
                .equipments(equipmentReports)
                .build();
    }

    // ────────────────────────────────────────────────────────────────────────
    // A8 — Complete phiếu → cập nhật kho
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionResponse completeSession(UUID sessionId, CompleteAuditSessionRequest request) {
        AuditSession session = getSessionOrThrow(sessionId);
        assertInProgress(session);

        UUID adminId = getCurrentUserId();
        validateInventorySnapshotStillCurrent(sessionId);
        validateNoCriticalScanIssues(sessionId);
        validateConfirmedQuantityLosses(sessionId, request);
        validateConfirmedMissingLabels(sessionId, request);
        validateConfirmedMissingSkuCodes(sessionId, request);
        Set<String> confirmedLostSkuCodes = new HashSet<>(normalizeSubmittedSkuCodes(request));
        appendCompletionNotes(session, request);

        // ── BY_QUANTITY ──────────────────────────────────────────────────────
        List<AuditSessionItem> byQuantityItems = itemRepository.findByQuantityItemsWithCount(sessionId);
        handleByQuantityComplete(session, byQuantityItems, adminId);

        // ── BY_SERIAL ────────────────────────────────────────────────────────
        List<UUID> serialEquipmentIds = itemRepository.findDistinctEquipmentIdsBySerialInSession(sessionId);
        for (UUID equipmentId : serialEquipmentIds) {
            handleBySerialComplete(sessionId, equipmentId, session.getName(), adminId, confirmedLostSkuCodes);
        }

        // Đóng phiếu
        session.setStatus(AuditSessionStatus.COMPLETED);
        session.setCompletedAt(OffsetDateTime.now());
        sessionRepository.save(session);

        log.info("Phiếu kiểm kê hoàn thành: sessionId={}", sessionId);
        return toSessionResponse(session);
    }

    // ────────────────────────────────────────────────────────────────────────
    // A9 — Hủy phiếu IN_PROGRESS
    // ────────────────────────────────────────────────────────────────────────
    @Override
    @Transactional
    public AuditSessionResponse cancelSession(UUID sessionId, CancelAuditSessionRequest request) {
        AuditSession session = getSessionOrThrow(sessionId);
        assertInProgress(session);

        UUID adminId = getCurrentUserId();
        appendCancellationNotes(session, request);
        session.setStatus(AuditSessionStatus.CANCELLED);
        session.setCancelledAt(OffsetDateTime.now());
        session.setCancelledBy(adminId);
        sessionRepository.save(session);

        log.info("Phiếu kiểm kê đã hủy: sessionId={}, cancelledBy={}", sessionId, adminId);
        return toSessionResponse(session);
    }

    // ────────────────────────────────────────────────────────────────────────
    // Private helpers
    // ────────────────────────────────────────────────────────────────────────

    private void assertNoOpenSession() {
        if (sessionRepository.existsByStatus(AuditSessionStatus.IN_PROGRESS)) {
            throw new ConflictException(
                    "Đang có phiếu kiểm kê IN_PROGRESS. Vui lòng hoàn tất hoặc hủy phiếu hiện tại trước khi tạo phiếu mới.");
        }
    }

    private void validateInventorySnapshotStillCurrent(UUID sessionId) {
        List<AuditSessionItem> items = itemRepository.findAllBySessionId(sessionId);
        if (items.isEmpty()) {
            return;
        }

        List<String> conflicts = new ArrayList<>();
        validateQuantitySnapshotStillCurrent(items, conflicts);
        validateSerialSnapshotStillCurrent(items, conflicts);

        if (!conflicts.isEmpty()) {
            throw new ConflictException(
                    "Dữ liệu kho đã thay đổi sau khi tạo phiếu kiểm kê: "
                            + previewLabels(conflicts)
                            + ". Vui lòng tạo phiếu kiểm kê mới để lấy snapshot hiện tại.");
        }
    }

    private void validateQuantitySnapshotStillCurrent(
            List<AuditSessionItem> items,
            List<String> conflicts
    ) {
        List<AuditSessionItem> quantityItems = items.stream()
                .filter(item -> item.getSkuId() == null)
                .toList();
        if (quantityItems.isEmpty()) {
            return;
        }

        Set<UUID> equipmentIds = quantityItems.stream()
                .map(AuditSessionItem::getEquipmentId)
                .collect(Collectors.toSet());
        Map<UUID, Equipment> equipmentMap = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, equipment -> equipment));
        Map<UUID, String> equipmentNames = equipmentMap.values().stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        Set<UUID> batchIds = quantityItems.stream()
                .map(AuditSessionItem::getBatchId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, ImportBatch> batchMap = importBatchRepository.findAllById(batchIds).stream()
                .collect(Collectors.toMap(ImportBatch::getId, batch -> batch));

        for (AuditSessionItem item : quantityItems) {
            String equipmentLabel = formatEquipmentLabel(item.getEquipmentId(), equipmentNames);
            if (item.getBatchId() == null) {
                Equipment equipment = equipmentMap.get(item.getEquipmentId());
                if (equipment == null) {
                    conflicts.add(equipmentLabel + " không còn tồn tại hoặc đã bị xóa");
                    continue;
                }

                int snapshotQuantity = resolveQuantityItemSystemQuantity(item);
                int currentExpectedQuantity = resolveExpectedWarehouseQuantity(equipment);
                if (snapshotQuantity != currentExpectedQuantity) {
                    conflicts.add(equipmentLabel
                            + " expected đổi từ " + snapshotQuantity
                            + " sang " + currentExpectedQuantity);
                }
                continue;
            }

            ImportBatch batch = batchMap.get(item.getBatchId());
            if (batch == null) {
                conflicts.add(equipmentLabel + " có lô kiểm kê không còn tồn tại: " + item.getBatchId());
                continue;
            }
            if (item.getSystemQuantity() != null
                    && !Objects.equals(item.getSystemQuantity(), batch.getUsableQuantity())) {
                conflicts.add(equipmentLabel
                        + " / " + batch.getBatchCode()
                        + " usable đổi từ " + item.getSystemQuantity()
                        + " sang " + batch.getUsableQuantity());
            }
        }
    }

    private void validateSerialSnapshotStillCurrent(
            List<AuditSessionItem> items,
            List<String> conflicts
    ) {
        List<AuditSessionItem> serialItems = items.stream()
                .filter(item -> item.getSkuId() != null)
                .toList();
        if (serialItems.isEmpty()) {
            return;
        }

        Set<UUID> skuIds = serialItems.stream()
                .map(AuditSessionItem::getSkuId)
                .collect(Collectors.toSet());
        Map<UUID, EquipmentSku> skuMap = skuRepository.findAllById(skuIds).stream()
                .collect(Collectors.toMap(EquipmentSku::getId, sku -> sku));

        Set<SkuStatus> expectedWarehouseStatuses = EnumSet.of(
                SkuStatus.AVAILABLE,
                SkuStatus.RESERVED
        );
        Set<SkuStatus> expectedOutsideStatuses = EnumSet.of(SkuStatus.BORROWED);

        for (AuditSessionItem item : serialItems) {
            EquipmentSku sku = skuMap.get(item.getSkuId());
            String skuLabel = item.getSkuCode() == null ? String.valueOf(item.getSkuId()) : item.getSkuCode();
            if (sku == null) {
                conflicts.add("SKU " + skuLabel + " không còn tồn tại");
                continue;
            }

            SkuStatus currentStatus = sku.getStatus();
            if (item.isAutoConfirmed()) {
                if (!expectedOutsideStatuses.contains(currentStatus)) {
                    conflicts.add("SKU " + skuLabel
                            + " đã đổi trạng thái từ ngoài kho sang " + currentStatus);
                }
            } else if (!expectedWarehouseStatuses.contains(currentStatus)) {
                conflicts.add("SKU " + skuLabel
                        + " đã đổi trạng thái trong khi kiểm kê: " + currentStatus);
            }
        }
    }

    private void validateNoCriticalScanIssues(UUID sessionId) {
        Set<AuditScanResult> criticalResults = EnumSet.of(
                AuditScanResult.UNKNOWN,
                AuditScanResult.WRONG_BATCH,
                AuditScanResult.OUT_OF_RANGE,
                AuditScanResult.INVALID_FORMAT,
                AuditScanResult.INVALID_TYPE
        );

        Map<AuditScanResult, Long> issueCounts = scanRepository.findByAuditSessionId(sessionId).stream()
                .filter(scan -> criticalResults.contains(scan.getScanResult()))
                .collect(Collectors.groupingBy(
                        AuditSessionScan::getScanResult,
                        () -> new EnumMap<>(AuditScanResult.class),
                        Collectors.counting()));

        if (issueCounts.isEmpty()) {
            return;
        }

        String detail = issueCounts.entrySet().stream()
                .sorted(Comparator.comparing(entry -> entry.getKey().ordinal()))
                .map(entry -> entry.getKey() + "=" + entry.getValue())
                .collect(Collectors.joining(", "));
        throw new BadRequestException(
                "Phiếu kiểm kê còn mã scan cần xử lý trước khi complete: "
                        + detail
                        + ". Vui lòng kiểm tra file scan và import lại.");
    }

    private void validateConfirmedQuantityLosses(UUID sessionId, CompleteAuditSessionRequest request) {
        List<AuditSessionItem> quantityItems = itemRepository.findAllBySessionId(sessionId).stream()
                .filter(item -> item.getSkuId() == null)
                .toList();
        Map<UUID, CompleteAuditSessionRequest.ConfirmedQuantityLoss> submittedLosses =
                normalizeSubmittedQuantityLosses(request);

        if (quantityItems.isEmpty()) {
            if (!submittedLosses.isEmpty()) {
                throw new BadRequestException(
                        "Phiếu kiểm kê không có thiết bị BY_QUANTITY, không cần gửi confirmedQuantityLosses.");
            }
            return;
        }

        Set<UUID> equipmentIds = quantityItems.stream()
                .map(AuditSessionItem::getEquipmentId)
                .collect(Collectors.toSet());
        Map<UUID, String> equipmentNames = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, Equipment::getName));

        List<String> notCountedItems = new ArrayList<>();
        List<String> surplusItems = new ArrayList<>();
        Map<UUID, Integer> requiredLosses = new LinkedHashMap<>();

        for (AuditSessionItem item : quantityItems) {
            String equipmentLabel = formatEquipmentLabel(item.getEquipmentId(), equipmentNames);
            if (item.getCountedQuantity() == null) {
                notCountedItems.add(equipmentLabel);
                continue;
            }
            if (item.getCountedQuantity() < 0) {
                throw new BadRequestException(
                        "Số lượng kiểm kê của " + equipmentLabel + " không được âm.");
            }

            if (item.getBatchId() != null) {
                continue;
            }

            int expectedQuantity = resolveQuantityItemSystemQuantity(item);
            int countedQuantity = item.getCountedQuantity();
            if (countedQuantity > expectedQuantity) {
                surplusItems.add(equipmentLabel
                        + " thừa " + (countedQuantity - expectedQuantity)
                        + " (" + countedQuantity + "/" + expectedQuantity + ")");
            } else if (countedQuantity < expectedQuantity) {
                requiredLosses.merge(
                        item.getEquipmentId(),
                        expectedQuantity - countedQuantity,
                        Integer::sum);
            }
        }

        if (!notCountedItems.isEmpty()) {
            throw new BadRequestException(
                    "Còn thiết bị BY_QUANTITY chưa có kết quả kiểm kê: "
                            + previewLabels(notCountedItems));
        }
        if (!surplusItems.isEmpty()) {
            throw new BadRequestException(
                    "Có thiết bị BY_QUANTITY scan/đếm nhiều hơn số lượng cần có trong kho: "
                            + previewLabels(surplusItems)
                            + ". Hệ thống không tự động cộng tồn từ kiểm kê, vui lòng kiểm tra lại dữ liệu trước.");
        }

        if (requiredLosses.isEmpty()) {
            if (!submittedLosses.isEmpty()) {
                throw new BadRequestException(
                        "Phiếu kiểm kê không có thiết bị BY_QUANTITY bị thiếu, không cần gửi confirmedQuantityLosses.");
            }
            return;
        }

        if (submittedLosses.isEmpty()) {
            throw new BadRequestException(
                    "Còn " + requiredLosses.size()
                            + " thiết bị BY_QUANTITY bị thiếu số lượng. Admin cần xác nhận confirmedQuantityLosses trước khi complete.");
        }

        List<String> invalidEquipments = submittedLosses.keySet().stream()
                .filter(equipmentId -> !requiredLosses.containsKey(equipmentId))
                .map(equipmentId -> formatEquipmentLabel(equipmentId, equipmentNames))
                .toList();
        if (!invalidEquipments.isEmpty()) {
            throw new BadRequestException(
                    "confirmedQuantityLosses có thiết bị không thuộc danh sách thiếu số lượng: "
                            + previewLabels(invalidEquipments));
        }

        List<String> missingConfirmations = new ArrayList<>();
        List<String> quantityMismatches = new ArrayList<>();
        for (Map.Entry<UUID, Integer> entry : requiredLosses.entrySet()) {
            UUID equipmentId = entry.getKey();
            int requiredLostQuantity = entry.getValue();
            CompleteAuditSessionRequest.ConfirmedQuantityLoss submittedLoss = submittedLosses.get(equipmentId);
            String equipmentLabel = formatEquipmentLabel(equipmentId, equipmentNames);
            if (submittedLoss == null) {
                missingConfirmations.add(equipmentLabel + " thiếu " + requiredLostQuantity);
                continue;
            }
            if (!Objects.equals(submittedLoss.getLostQuantity(), requiredLostQuantity)) {
                quantityMismatches.add(equipmentLabel
                        + " cần xác nhận " + requiredLostQuantity
                        + " nhưng nhận " + submittedLoss.getLostQuantity());
            }
        }

        if (!missingConfirmations.isEmpty()) {
            throw new BadRequestException(
                    "Vẫn còn thiết bị BY_QUANTITY thiếu số lượng chưa được xác nhận: "
                            + previewLabels(missingConfirmations));
        }
        if (!quantityMismatches.isEmpty()) {
            throw new BadRequestException(
                    "confirmedQuantityLosses có số lượng xác nhận không khớp kết quả kiểm kê: "
                            + previewLabels(quantityMismatches));
        }
    }

    private void validateConfirmedMissingLabels(UUID sessionId, CompleteAuditSessionRequest request) {
        List<AuditSessionScan> missingScans = scanRepository
                .findByAuditSessionIdAndScanResult(sessionId, AuditScanResult.MISSING);
        List<AuditSessionScan> missingBatchScans = missingScans.stream()
                .filter(this::isBatchMissingScan)
                .toList();
        if (missingBatchScans.isEmpty()) {
            List<String> submittedLabels = normalizeSubmittedLabels(request);
            if (!submittedLabels.isEmpty()) {
                throw new BadRequestException(
                        "Phiếu kiểm kê không có mã tem MISSING, không cần gửi confirmedLostLabels.");
            }
            return;
        }

        List<String> submittedLabels = normalizeSubmittedLabels(request);
        if (submittedLabels.isEmpty()) {
            throw new BadRequestException(
                    "Còn " + missingBatchScans.size()
                            + " mã tem MISSING. Admin cần xác nhận confirmedLostLabels trước khi complete.");
        }

        Map<String, AuditSessionScan> missingByCode = missingBatchScans.stream()
                .collect(Collectors.toMap(
                        scan -> scan.getLabelCode().trim(),
                        scan -> scan,
                        (first, ignored) -> first));
        Map<String, List<AuditSessionScan>> missingByLabelNo = missingBatchScans.stream()
                .filter(scan -> scan.getLabelNo() != null && !scan.getLabelNo().isBlank())
                .collect(Collectors.groupingBy(scan -> scan.getLabelNo().trim()));

        Set<String> confirmedCodes = new HashSet<>();
        List<String> invalidLabels = new ArrayList<>();
        List<String> ambiguousLabels = new ArrayList<>();

        for (String submitted : submittedLabels) {
            AuditSessionScan matchedByCode = missingByCode.get(submitted);
            if (matchedByCode != null) {
                confirmedCodes.add(matchedByCode.getLabelCode());
                continue;
            }

            List<AuditSessionScan> matchesByLabelNo = missingByLabelNo.getOrDefault(submitted, List.of());
            if (matchesByLabelNo.size() == 1) {
                confirmedCodes.add(matchesByLabelNo.getFirst().getLabelCode());
            } else if (matchesByLabelNo.size() > 1) {
                ambiguousLabels.add(submitted);
            } else {
                invalidLabels.add(submitted);
            }
        }

        if (!ambiguousLabels.isEmpty()) {
            throw new BadRequestException(
                    "Một số labelNo bị trùng ở nhiều lô, vui lòng gửi mã tem đầy đủ: "
                            + previewLabels(ambiguousLabels));
        }
        if (!invalidLabels.isEmpty()) {
            throw new BadRequestException(
                    "confirmedLostLabels có mã không thuộc danh sách MISSING: "
                            + previewLabels(invalidLabels));
        }

        List<String> unconfirmed = missingByCode.keySet().stream()
                .filter(labelCode -> !confirmedCodes.contains(labelCode))
                .sorted()
                .toList();
        if (!unconfirmed.isEmpty()) {
            throw new BadRequestException(
                    "Vẫn còn " + unconfirmed.size()
                            + " mã MISSING chưa được xác nhận: " + previewLabels(unconfirmed));
        }
    }

    private void validateConfirmedMissingSkuCodes(UUID sessionId, CompleteAuditSessionRequest request) {
        List<AuditSessionItem> missingSerialItems = itemRepository.findAllBySessionId(sessionId).stream()
                .filter(item -> item.getSkuId() != null)
                .filter(item -> !item.isAutoConfirmed())
                .filter(item -> !Boolean.TRUE.equals(item.getIsFound()))
                .toList();
        List<String> submittedSkuCodes = normalizeSubmittedSkuCodes(request);

        if (missingSerialItems.isEmpty()) {
            if (!submittedSkuCodes.isEmpty()) {
                throw new BadRequestException(
                        "Phiếu kiểm kê không có SKU MISSING, không cần gửi confirmedLostSkuCodes.");
            }
            return;
        }

        validateNoReservedSkuIsMissing(missingSerialItems);

        if (submittedSkuCodes.isEmpty()) {
            throw new BadRequestException(
                    "Còn " + missingSerialItems.size()
                            + " SKU MISSING. Admin cần xác nhận confirmedLostSkuCodes trước khi complete.");
        }

        Map<String, AuditSessionItem> missingBySkuCode = missingSerialItems.stream()
                .collect(Collectors.toMap(
                        item -> normalizeScanCode(item.getSkuCode()),
                        item -> item,
                        (first, ignored) -> first));

        List<String> invalidSkuCodes = submittedSkuCodes.stream()
                .filter(skuCode -> !missingBySkuCode.containsKey(skuCode))
                .toList();
        if (!invalidSkuCodes.isEmpty()) {
            throw new BadRequestException(
                    "confirmedLostSkuCodes có mã không thuộc danh sách SKU MISSING: "
                            + previewLabels(invalidSkuCodes));
        }

        List<String> unconfirmed = missingBySkuCode.keySet().stream()
                .filter(skuCode -> !submittedSkuCodes.contains(skuCode))
                .sorted()
                .toList();
        if (!unconfirmed.isEmpty()) {
            throw new BadRequestException(
                    "Vẫn còn " + unconfirmed.size()
                            + " SKU MISSING chưa được xác nhận: " + previewLabels(unconfirmed));
        }
    }

    /**
     * RESERVED chỉ là giữ chỗ cho đơn mượn và thiết bị vẫn phải nằm trong kho.
     * Không cho complete/đánh LOST trực tiếp vì sẽ làm hỏng liên kết của đơn mượn.
     */
    private void validateNoReservedSkuIsMissing(List<AuditSessionItem> missingSerialItems) {
        Set<UUID> missingSkuIds = missingSerialItems.stream()
                .map(AuditSessionItem::getSkuId)
                .collect(Collectors.toSet());
        Map<UUID, SkuStatus> currentStatuses = skuRepository.findAllById(missingSkuIds).stream()
                .collect(Collectors.toMap(EquipmentSku::getId, EquipmentSku::getStatus));

        List<String> missingReservedSkuCodes = missingSerialItems.stream()
                .filter(item -> currentStatuses.get(item.getSkuId()) == SkuStatus.RESERVED)
                .map(item -> item.getSkuCode() == null
                        ? String.valueOf(item.getSkuId())
                        : item.getSkuCode())
                .sorted()
                .toList();

        if (!missingReservedSkuCodes.isEmpty()) {
            throw new BadRequestException(
                    "Có SKU đang RESERVED nhưng chưa được quét: "
                            + previewLabels(missingReservedSkuCodes)
                            + ". Thiết bị RESERVED chưa bàn giao và vẫn phải có trong kho. "
                            + "Vui lòng xử lý hoặc đổi SKU giữ chỗ trong đơn mượn, sau đó hủy và tạo lại phiếu kiểm kê.");
        }
    }

    private boolean isBatchMissingScan(AuditSessionScan scan) {
        return scan.getAuditSessionItem() != null
                && scan.getAuditSessionItem().getBatchId() != null;
    }

    private boolean isSerialMissingScan(AuditSessionScan scan) {
        return scan.getAuditSessionItem() != null
                && scan.getAuditSessionItem().getSkuId() != null;
    }

    private List<String> normalizeSubmittedLabels(CompleteAuditSessionRequest request) {
        if (request == null || request.getConfirmedLostLabels() == null) {
            return List.of();
        }
        return request.getConfirmedLostLabels().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(label -> !label.isBlank())
                .distinct()
                .toList();
    }

    private List<String> normalizeSubmittedSkuCodes(CompleteAuditSessionRequest request) {
        if (request == null || request.getConfirmedLostSkuCodes() == null) {
            return List.of();
        }
        return request.getConfirmedLostSkuCodes().stream()
                .filter(Objects::nonNull)
                .map(this::normalizeScanCode)
                .filter(code -> !code.isBlank())
                .distinct()
                .toList();
    }

    private Map<UUID, CompleteAuditSessionRequest.ConfirmedQuantityLoss> normalizeSubmittedQuantityLosses(
            CompleteAuditSessionRequest request
    ) {
        if (request == null || request.getConfirmedQuantityLosses() == null) {
            return Map.of();
        }

        Map<UUID, CompleteAuditSessionRequest.ConfirmedQuantityLoss> lossesByEquipment = new LinkedHashMap<>();
        List<String> invalidRows = new ArrayList<>();
        List<UUID> duplicatedEquipmentIds = new ArrayList<>();

        for (int index = 0; index < request.getConfirmedQuantityLosses().size(); index++) {
            CompleteAuditSessionRequest.ConfirmedQuantityLoss loss =
                    request.getConfirmedQuantityLosses().get(index);
            if (loss == null) {
                continue;
            }

            int rowNumber = index + 1;
            if (loss.getEquipmentId() == null) {
                invalidRows.add("row " + rowNumber + " thiếu equipmentId");
                continue;
            }
            if (loss.getLostQuantity() == null || loss.getLostQuantity() <= 0) {
                invalidRows.add("row " + rowNumber + " lostQuantity phải > 0");
                continue;
            }
            if (lossesByEquipment.putIfAbsent(loss.getEquipmentId(), loss) != null) {
                duplicatedEquipmentIds.add(loss.getEquipmentId());
            }
        }

        if (!invalidRows.isEmpty()) {
            throw new BadRequestException(
                    "confirmedQuantityLosses không hợp lệ: " + previewLabels(invalidRows));
        }
        if (!duplicatedEquipmentIds.isEmpty()) {
            throw new BadRequestException(
                    "confirmedQuantityLosses bị trùng equipmentId: " + previewIds(duplicatedEquipmentIds));
        }
        return lossesByEquipment;
    }

    private String formatEquipmentLabel(UUID equipmentId, Map<UUID, String> equipmentNames) {
        String equipmentName = equipmentNames.get(equipmentId);
        if (equipmentName == null || equipmentName.isBlank()) {
            return String.valueOf(equipmentId);
        }
        return equipmentName + " (" + equipmentId + ")";
    }

    private String previewLabels(List<String> labels) {
        int previewSize = Math.min(labels.size(), 10);
        String preview = String.join(", ", labels.subList(0, previewSize));
        if (labels.size() > previewSize) {
            return preview + ", ...";
        }
        return preview;
    }

    private void appendCompletionNotes(AuditSession session, CompleteAuditSessionRequest request) {
        if (request == null || request.getNotes() == null || request.getNotes().isBlank()) {
            return;
        }

        String noteToAppend = "[Complete] " + request.getNotes().trim();
        if (session.getNotes() == null || session.getNotes().isBlank()) {
            session.setNotes(noteToAppend);
        } else {
            session.setNotes(session.getNotes() + "\n" + noteToAppend);
        }
    }

    private void appendCancellationNotes(AuditSession session, CancelAuditSessionRequest request) {
        if (request == null || request.getReason() == null || request.getReason().isBlank()) {
            return;
        }

        String noteToAppend = "[Cancel] " + request.getReason().trim();
        if (session.getNotes() == null || session.getNotes().isBlank()) {
            session.setNotes(noteToAppend);
        } else {
            session.setNotes(session.getNotes() + "\n" + noteToAppend);
        }
    }

    private List<BatchAuditContext> getBatchAuditContexts(UUID sessionId) {
        List<AuditSessionItem> items = itemRepository.findAllBySessionId(sessionId).stream()
                .filter(item -> item.getSkuId() == null)
                .filter(item -> item.getBatchId() != null)
                .toList();

        Set<UUID> batchIds = items.stream()
                .map(AuditSessionItem::getBatchId)
                .collect(Collectors.toSet());
        Map<UUID, ImportBatch> batchMap = importBatchRepository.findAllById(batchIds).stream()
                .collect(Collectors.toMap(ImportBatch::getId, batch -> batch));

        Set<UUID> equipmentIds = items.stream()
                .map(AuditSessionItem::getEquipmentId)
                .collect(Collectors.toSet());
        Map<UUID, Equipment> equipmentMap = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, equipment -> equipment));

        List<BatchAuditContext> contexts = new ArrayList<>();
        for (AuditSessionItem item : items) {
            ImportBatch batch = batchMap.get(item.getBatchId());
            Equipment equipment = equipmentMap.get(item.getEquipmentId());
            if (batch == null || equipment == null) {
                throw new ResourceNotFoundException(
                        "Không thể resolve lô/thiết bị cho item kiểm kê: " + item.getId());
            }
            contexts.add(new BatchAuditContext(item, batch, equipment));
        }
        return contexts;
    }

    private List<QuantityAuditContext> getQuantityAuditContexts(UUID sessionId) {
        List<AuditSessionItem> items = itemRepository.findAllBySessionId(sessionId).stream()
                .filter(item -> item.getSkuId() == null)
                .filter(item -> item.getBatchId() == null)
                .toList();
        if (items.isEmpty()) {
            return List.of();
        }

        Set<UUID> equipmentIds = items.stream()
                .map(AuditSessionItem::getEquipmentId)
                .collect(Collectors.toSet());
        Map<UUID, Equipment> equipmentMap = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, equipment -> equipment));

        List<QuantityAuditContext> contexts = new ArrayList<>();
        for (AuditSessionItem item : items) {
            Equipment equipment = equipmentMap.get(item.getEquipmentId());
            if (equipment == null) {
                throw new ResourceNotFoundException(
                        "Không thể resolve thiết bị cho item kiểm kê số lượng: " + item.getId());
            }
            contexts.add(new QuantityAuditContext(item, equipment));
        }
        return contexts;
    }

    private List<BatchAuditContext> getQuantityLabelContexts(
            List<QuantityAuditContext> quantityContexts,
            List<BatchAuditContext> legacyBatchContexts
    ) {
        if (quantityContexts.isEmpty()) {
            return new ArrayList<>(legacyBatchContexts);
        }

        List<BatchAuditContext> contexts = new ArrayList<>();
        for (QuantityAuditContext quantityContext : quantityContexts) {
            List<ImportBatch> batches = importBatchRepository
                    .findByEquipmentIdOrderByCreatedAtDesc(quantityContext.equipment().getId());
            for (ImportBatch batch : batches) {
                if (batch.getQuantity() <= 0) {
                    continue;
                }
                contexts.add(new BatchAuditContext(
                        quantityContext.item(),
                        batch,
                        quantityContext.equipment()));
            }
        }
        return contexts;
    }

    private List<SerialAuditContext> getSerialAuditContexts(UUID sessionId) {
        List<AuditSessionItem> items = itemRepository.findAllBySessionId(sessionId).stream()
                .filter(item -> item.getSkuId() != null)
                .toList();
        if (items.isEmpty()) {
            return List.of();
        }

        Set<UUID> equipmentIds = items.stream()
                .map(AuditSessionItem::getEquipmentId)
                .collect(Collectors.toSet());
        Map<UUID, Equipment> equipmentMap = equipmentRepository.findAllById(equipmentIds).stream()
                .collect(Collectors.toMap(Equipment::getId, equipment -> equipment));

        List<SerialAuditContext> contexts = new ArrayList<>();
        for (AuditSessionItem item : items) {
            Equipment equipment = equipmentMap.get(item.getEquipmentId());
            if (equipment == null) {
                throw new ResourceNotFoundException(
                        "Không thể resolve thiết bị cho SKU kiểm kê: " + item.getId());
            }
            contexts.add(new SerialAuditContext(item, equipment));
        }
        return contexts;
    }

    private List<String> readScannedLabelCodes(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File import scan không được để trống.");
        }

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BadRequestException("File Excel không có sheet dữ liệu.");
            }

            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            List<String> codes = new ArrayList<>();

            for (Row row : sheet) {
                Cell cell = row.getCell(0);
                String value = formatter.formatCellValue(cell).trim();
                if (value.isBlank() || isScanInputHeader(value)) {
                    continue;
                }
                codes.add(value);
            }
            return codes;
        } catch (IOException e) {
            throw new BadRequestException("Không thể đọc file Excel scan: " + e.getMessage());
        }
    }

    private boolean isScanInputHeader(String value) {
        String normalized = value.trim()
                .toLowerCase(Locale.ROOT)
                .replaceFirst("\\s*\\*\\s*$", "")
                .trim();
        return normalized.equals("mã đã quét")
                || normalized.equals("ma da quet")
                || normalized.equals("mã tem")
                || normalized.equals("ma tem")
                || normalized.equals("mã scan")
                || normalized.equals("ma scan")
                || normalized.equals("mã sku")
                || normalized.equals("ma sku")
                || normalized.equals("sku code")
                || normalized.equals("sku_code")
                || normalized.equals("scan code")
                || normalized.equals("scan_code")
                || normalized.equals("label code")
                || normalized.equals("label_code")
                || normalized.equals("scanned label code");
    }

    private void resetSerialScanState(List<SerialAuditContext> serialContexts) {
        if (serialContexts.isEmpty()) {
            return;
        }
        for (SerialAuditContext context : serialContexts) {
            if (context.requiredToScan()) {
                context.item().setIsFound(null);
            }
        }
        itemRepository.saveAll(serialContexts.stream()
                .map(SerialAuditContext::item)
                .toList());
    }

    private String normalizeScanCode(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private ScanClassification classifyScanCode(
            UUID sessionId,
            String rawCode,
            Map<String, SerialAuditContext> contextBySkuCode,
            List<String> batchCodesByLengthDesc,
            Map<String, BatchAuditContext> contextByBatchCode,
            UUID scannedBy,
            Set<String> validSkuCodes,
            Map<UUID, Set<String>> validLabelsByItem
    ) {
        String labelCode = normalizeScanCode(rawCode);
        if (labelCode.isBlank()) {
            return new ScanClassification(buildScan(
                    sessionId, null, null, null, "", AuditScanResult.INVALID_FORMAT, scannedBy));
        }

        SerialAuditContext serialContext = contextBySkuCode.get(labelCode);
        if (serialContext != null) {
            if (validSkuCodes.contains(labelCode)) {
                return new ScanClassification(buildScan(
                        sessionId,
                        serialContext.item(),
                        serialContext.equipment().getId(),
                        null,
                        serialContext.scanCode(),
                        AuditScanResult.DUPLICATE,
                        scannedBy));
            }

            validSkuCodes.add(labelCode);
            serialContext.item().setIsFound(true);
            return new ScanClassification(buildScan(
                    sessionId,
                    serialContext.item(),
                    serialContext.equipment().getId(),
                    null,
                    serialContext.scanCode(),
                    AuditScanResult.VALID,
                    scannedBy));
        }

        for (String batchCode : batchCodesByLengthDesc) {
            String prefix = batchCode + "-";
            if (!labelCode.startsWith(prefix)) {
                continue;
            }

            BatchAuditContext context = contextByBatchCode.get(batchCode);
            String labelNoPart = labelCode.substring(prefix.length()).trim();
            if (!isDigits(labelNoPart)) {
                return new ScanClassification(buildScan(
                        sessionId,
                        context.item(),
                        context.equipment().getId(),
                        labelNoPart,
                        labelCode,
                        AuditScanResult.INVALID_FORMAT,
                        scannedBy));
            }

            Integer sequence = parseSequence(labelNoPart);
            if (sequence == null) {
                return new ScanClassification(buildScan(
                        sessionId,
                        context.item(),
                        context.equipment().getId(),
                        labelNoPart,
                        labelCode,
                        AuditScanResult.INVALID_FORMAT,
                        scannedBy));
            }
            String normalizedLabelNo = context.formatLabelNo(sequence);
            String displayLabelCode = context.labelCode(sequence);
            String normalizedLabelCode = normalizeScanCode(displayLabelCode);
            if (sequence < 1 || sequence > context.batch().getQuantity()) {
                return new ScanClassification(buildScan(
                        sessionId,
                        context.item(),
                        context.equipment().getId(),
                        normalizedLabelNo,
                        displayLabelCode,
                        AuditScanResult.OUT_OF_RANGE,
                        scannedBy));
            }

            Set<String> validLabels = validLabelsByItem.computeIfAbsent(
                    context.item().getId(), ignored -> new HashSet<>());
            if (validLabels.contains(normalizedLabelCode)) {
                return new ScanClassification(buildScan(
                        sessionId,
                        context.item(),
                        context.equipment().getId(),
                        normalizedLabelNo,
                        displayLabelCode,
                        AuditScanResult.DUPLICATE,
                        scannedBy));
            }

            validLabels.add(normalizedLabelCode);
            return new ScanClassification(buildScan(
                    sessionId,
                    context.item(),
                    context.equipment().getId(),
                    normalizedLabelNo,
                    displayLabelCode,
                    AuditScanResult.VALID,
                    scannedBy));
        }

        ParsedLabelCode parsed = parseByLastDash(labelCode);
        if (parsed == null || !isDigits(parsed.labelNo())) {
            return new ScanClassification(buildScan(
                    sessionId, null, null, null, labelCode, AuditScanResult.INVALID_FORMAT, scannedBy));
        }

        List<ImportBatch> existingBatches = importBatchRepository.findAllByBatchCode(parsed.batchCode());
        if (!existingBatches.isEmpty()) {
            UUID equipmentId = existingBatches.getFirst().getEquipment().getId();
            return new ScanClassification(buildScan(
                    sessionId,
                    null,
                    equipmentId,
                    parsed.labelNo(),
                    labelCode,
                    AuditScanResult.WRONG_BATCH,
                    scannedBy));
        }

        return new ScanClassification(buildScan(
                sessionId,
                null,
                null,
                parsed.labelNo(),
                labelCode,
                AuditScanResult.UNKNOWN,
                scannedBy));
    }

    private ParsedLabelCode parseByLastDash(String labelCode) {
        int lastDash = labelCode == null ? -1 : labelCode.lastIndexOf('-');
        if (lastDash <= 0 || lastDash >= labelCode.length() - 1) {
            return null;
        }
        return new ParsedLabelCode(labelCode.substring(0, lastDash), labelCode.substring(lastDash + 1));
    }

    private boolean isDigits(String value) {
        return value != null && !value.isBlank() && value.chars().allMatch(Character::isDigit);
    }

    private Integer parseSequence(String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private AuditSessionScan buildScan(
            UUID sessionId,
            AuditSessionItem item,
            UUID equipmentId,
            String labelNo,
            String labelCode,
            AuditScanResult result,
            UUID scannedBy
    ) {
        return AuditSessionScan.builder()
                .auditSessionId(sessionId)
                .auditSessionItem(item)
                .equipmentId(equipmentId)
                .labelNo(labelNo)
                .labelCode(labelCode)
                .scanResult(result)
                .scannedBy(scannedBy)
                .build();
    }

    private List<AuditSessionEquipmentReportResponse> buildEquipmentReports(
            List<AuditSessionEquipmentScanSummaryResponse> equipmentSummaries,
            List<AuditSessionScan> scans,
            List<SerialAuditContext> serialContexts
    ) {
        if (equipmentSummaries == null || equipmentSummaries.isEmpty()) {
            return List.of();
        }

        Set<UUID> equipmentIds = equipmentSummaries.stream()
                .map(AuditSessionEquipmentScanSummaryResponse::getEquipmentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, List<AuditSessionScan>> scansByEquipmentId = scans.stream()
                .filter(scan -> scan.getEquipmentId() != null)
                .collect(Collectors.groupingBy(AuditSessionScan::getEquipmentId));
        Map<UUID, List<AuditSessionBorrowExplanationResponse>> borrowExplanations =
                buildBorrowExplanations(equipmentIds, serialContexts);
        Map<UUID, List<AuditSessionBatchBreakdownResponse>> batchBreakdowns =
                buildBatchBreakdowns(scans, equipmentIds);

        return equipmentSummaries.stream()
                .map(summary -> {
                    UUID equipmentId = summary.getEquipmentId();
                    List<AuditSessionScan> equipmentScans = scansByEquipmentId.getOrDefault(
                            equipmentId, List.of());
                    List<AuditSessionBorrowExplanationResponse> borrows =
                            borrowExplanations.getOrDefault(equipmentId, List.of());
                    int activeBorrowedQuantity = summary.getManagementType() == ManagementType.BY_QUANTITY
                            ? borrows.stream()
                                    .map(AuditSessionBorrowExplanationResponse::getQuantity)
                                    .filter(Objects::nonNull)
                                    .reduce(0, Integer::sum)
                            : defaultInt(summary.getAutoConfirmedCount());
                    int activeExportedQuantity = 0;
                    int excludedFromWarehouseQuantity = activeBorrowedQuantity + activeExportedQuantity;
                    Integer expectedInWarehouse = summary.getExpectedQuantity();
                    boolean notImported = "NOT_IMPORTED".equals(summary.getStatus());
                    Integer countedQuantity = notImported ? null : summary.getCountedQuantity();
                    Integer systemTotalQuantity = expectedInWarehouse == null
                            ? null
                            : expectedInWarehouse + excludedFromWarehouseQuantity;
                    Integer variance = countedQuantity == null || expectedInWarehouse == null
                            ? null
                            : countedQuantity - expectedInWarehouse;
                    int scanIssueCount = defaultInt(summary.getWrongBatchCount())
                            + defaultInt(summary.getOutOfRangeCount())
                            + defaultInt(summary.getInvalidFormatCount())
                            + defaultInt(summary.getInvalidTypeCount());

                    return AuditSessionEquipmentReportResponse.builder()
                            .equipmentId(equipmentId)
                            .equipmentName(summary.getEquipmentName())
                            .managementType(summary.getManagementType())
                            .auditSessionItemIds(summary.getAuditSessionItemIds())
                            .systemTotalQuantity(systemTotalQuantity)
                            .activeBorrowedQuantity(activeBorrowedQuantity)
                            .activeExportedQuantity(activeExportedQuantity)
                            .excludedFromWarehouseQuantity(excludedFromWarehouseQuantity)
                            .expectedInWarehouse(expectedInWarehouse)
                            .countedQuantity(countedQuantity)
                            .variance(variance)
                            .rawScanRows((int) equipmentScans.stream()
                                    .filter(scan -> scan.getScanResult() != AuditScanResult.MISSING)
                                    .count())
                            .validCount(summary.getValidCount())
                            .duplicateScanCount(summary.getDuplicateCount())
                            .missingCount(summary.getMissingCount())
                            .scanIssueCount(scanIssueCount)
                            .autoConfirmedCount(summary.getAutoConfirmedCount())
                            .status(summary.getStatus())
                            .requiresConfirmation(!"MATCHED".equals(summary.getStatus()))
                            .borrowExplanations(borrows)
                            .batchBreakdown(batchBreakdowns.getOrDefault(equipmentId, List.of()))
                            .batchConclusionMode("REFERENCE_ONLY")
                            .build();
                })
                .toList();
    }

    private Map<UUID, List<AuditSessionBorrowExplanationResponse>> buildBorrowExplanations(
            Set<UUID> equipmentIds,
            List<SerialAuditContext> serialContexts
    ) {
        if (equipmentIds == null || equipmentIds.isEmpty()) {
            return Map.of();
        }

        Set<UUID> serialEquipmentIds = serialContexts == null
                ? Set.of()
                : serialContexts.stream()
                        .map(context -> context.equipment().getId())
                        .collect(Collectors.toSet());
        List<UUID> quantityEquipmentIds = equipmentIds.stream()
                .filter(equipmentId -> !serialEquipmentIds.contains(equipmentId))
                .toList();
        List<BorrowRequestDetail> details = quantityEquipmentIds.isEmpty()
                ? List.of()
                : borrowRequestDetailRepository.findHandedOverOutstandingDetailsByEquipmentIds(
                        quantityEquipmentIds,
                        ACTIVE_OUTSIDE_BORROW_STATUSES);
        Set<UUID> requesterIds = details.stream()
                .map(BorrowRequestDetail::getBorrowRequest)
                .filter(Objects::nonNull)
                .map(BorrowRequest::getRequesterId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, User> userMap = requesterIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(requesterIds).stream()
                        .collect(Collectors.toMap(User::getId, user -> user));

        Map<UUID, List<AuditSessionBorrowExplanationResponse>> explanations = details.stream()
                .collect(Collectors.groupingBy(
                        detail -> detail.getEquipment().getId(),
                        LinkedHashMap::new,
                        Collectors.mapping(
                                detail -> toBorrowExplanation(detail, userMap),
                                Collectors.toList())));

        Map<UUID, AuditSessionBorrowExplanationResponse> serialExplanations =
                loadSerialBorrowExplanations(serialContexts);
        if (serialContexts != null) {
            serialContexts.stream()
                    .filter(context -> !context.requiredToScan())
                    .sorted(Comparator.comparing(
                            SerialAuditContext::scanCode,
                            Comparator.nullsLast(String::compareTo)))
                    .forEach(context -> {
                        AuditSessionBorrowExplanationResponse explanation =
                                serialExplanations.get(context.item().getSkuId());
                        if (explanation != null) {
                            explanations.computeIfAbsent(
                                            context.equipment().getId(),
                                            ignored -> new ArrayList<>())
                                    .add(explanation);
                        }
                    });
        }
        return explanations;
    }

    private AuditSessionBorrowExplanationResponse toBorrowExplanation(
            BorrowRequestDetail detail,
            Map<UUID, User> userMap
    ) {
        BorrowRequest request = detail.getBorrowRequest();
        User requester = request == null ? null : userMap.get(request.getRequesterId());
        return AuditSessionBorrowExplanationResponse.builder()
                .requestId(request != null ? request.getId() : null)
                .requestCode(request != null ? shortBorrowCode(request.getId()) : null)
                .requesterId(request != null ? request.getRequesterId() : null)
                .requesterName(requester != null ? requester.getFullName() : null)
                .requesterEmail(requester != null ? requester.getEmail() : null)
                .quantity(detail.effectiveOutstandingQuantity())
                .status(request != null ? request.getStatus() : null)
                .expectedBorrowDate(request != null ? request.getExpectedBorrowDate() : null)
                .expectedReturnDate(request != null ? request.getExpectedReturnDate() : null)
                .build();
    }

    private Map<UUID, AuditSessionBorrowExplanationResponse> loadSerialBorrowExplanations(
            List<SerialAuditContext> serialContexts
    ) {
        if (serialContexts == null || serialContexts.isEmpty()) {
            return Map.of();
        }

        List<SerialAuditContext> borrowedContexts = serialContexts.stream()
                .filter(context -> !context.requiredToScan())
                .toList();
        if (borrowedContexts.isEmpty()) {
            return Map.of();
        }

        Set<UUID> borrowedSkuIds = borrowedContexts.stream()
                .map(context -> context.item().getSkuId())
                .collect(Collectors.toSet());
        List<BorrowDetailSku> assignments = borrowDetailSkuRepository
                .findActiveBorrowedAssignmentsBySkuIds(
                        borrowedSkuIds,
                        ACTIVE_OUTSIDE_BORROW_STATUSES);
        Map<UUID, BorrowDetailSku> assignmentBySkuId = assignments.stream()
                .collect(Collectors.toMap(
                        assignment -> assignment.getEquipmentSku().getId(),
                        assignment -> assignment,
                        this::selectNewestBorrowAssignment,
                        LinkedHashMap::new));

        Set<UUID> requesterIds = assignments.stream()
                .map(BorrowDetailSku::getBorrowRequestDetail)
                .map(BorrowRequestDetail::getBorrowRequest)
                .filter(Objects::nonNull)
                .map(BorrowRequest::getRequesterId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, User> userMap = requesterIds.isEmpty()
                ? Map.of()
                : userRepository.findAllById(requesterIds).stream()
                        .collect(Collectors.toMap(User::getId, user -> user));

        Map<UUID, AuditSessionBorrowExplanationResponse> result = new LinkedHashMap<>();
        for (SerialAuditContext context : borrowedContexts) {
            UUID skuId = context.item().getSkuId();
            BorrowDetailSku assignment = assignmentBySkuId.get(skuId);
            result.put(skuId, toSerialBorrowExplanation(context, assignment, userMap));
        }
        return result;
    }

    private BorrowDetailSku selectNewestBorrowAssignment(
            BorrowDetailSku first,
            BorrowDetailSku second
    ) {
        OffsetDateTime firstCreatedAt = first.getBorrowRequestDetail().getBorrowRequest().getCreatedAt();
        OffsetDateTime secondCreatedAt = second.getBorrowRequestDetail().getBorrowRequest().getCreatedAt();
        if (firstCreatedAt == null) {
            return second;
        }
        if (secondCreatedAt == null) {
            return first;
        }
        return secondCreatedAt.isAfter(firstCreatedAt) ? second : first;
    }

    private AuditSessionBorrowExplanationResponse toSerialBorrowExplanation(
            SerialAuditContext context,
            BorrowDetailSku assignment,
            Map<UUID, User> userMap
    ) {
        if (assignment == null) {
            return AuditSessionBorrowExplanationResponse.builder()
                    .skuId(context.item().getSkuId())
                    .skuCode(context.item().getSkuCode())
                    .quantity(1)
                    .build();
        }

        BorrowRequest request = assignment.getBorrowRequestDetail().getBorrowRequest();
        User requester = request == null ? null : userMap.get(request.getRequesterId());
        return AuditSessionBorrowExplanationResponse.builder()
                .skuId(context.item().getSkuId())
                .skuCode(context.item().getSkuCode())
                .requestId(request != null ? request.getId() : null)
                .requestCode(request != null ? shortBorrowCode(request.getId()) : null)
                .requesterId(request != null ? request.getRequesterId() : null)
                .requesterName(requester != null ? requester.getFullName() : null)
                .requesterEmail(requester != null ? requester.getEmail() : null)
                .quantity(1)
                .status(request != null ? request.getStatus() : null)
                .expectedBorrowDate(request != null ? request.getExpectedBorrowDate() : null)
                .expectedReturnDate(request != null ? request.getExpectedReturnDate() : null)
                .build();
    }

    private Map<UUID, List<AuditSessionBatchBreakdownResponse>> buildBatchBreakdowns(
            List<AuditSessionScan> scans,
            Set<UUID> sessionEquipmentIds
    ) {
        Map<UUID, Map<String, Integer>> scannedByEquipmentAndBatch = new LinkedHashMap<>();
        for (AuditSessionScan scan : scans) {
            if (scan.getScanResult() != AuditScanResult.VALID
                    || scan.getEquipmentId() == null
                    || scan.getLabelNo() == null) {
                continue;
            }

            ParsedLabelCode parsed = parseByLastDash(scan.getLabelCode());
            if (parsed == null || parsed.batchCode().isBlank()) {
                continue;
            }
            scannedByEquipmentAndBatch
                    .computeIfAbsent(scan.getEquipmentId(), ignored -> new LinkedHashMap<>())
                    .merge(parsed.batchCode(), 1, Integer::sum);
        }
        if (scannedByEquipmentAndBatch.isEmpty()) {
            return Map.of();
        }

        List<UUID> equipmentIds = scannedByEquipmentAndBatch.keySet().stream()
                .filter(sessionEquipmentIds::contains)
                .toList();
        Map<String, ImportBatch> batchByKey = equipmentIds.isEmpty()
                ? Map.of()
                : importBatchRepository.findByEquipmentIds(equipmentIds).stream()
                        .collect(Collectors.toMap(
                                batch -> batchLookupKey(batch.getEquipment().getId(), batch.getBatchCode()),
                                batch -> batch,
                                (first, ignored) -> first));

        Map<UUID, List<AuditSessionBatchBreakdownResponse>> result = new LinkedHashMap<>();
        for (Map.Entry<UUID, Map<String, Integer>> equipmentEntry : scannedByEquipmentAndBatch.entrySet()) {
            UUID equipmentId = equipmentEntry.getKey();
            if (!sessionEquipmentIds.contains(equipmentId)) {
                continue;
            }

            List<AuditSessionBatchBreakdownResponse> breakdowns = equipmentEntry.getValue().entrySet().stream()
                    .sorted(Map.Entry.comparingByKey())
                    .map(batchEntry -> {
                        ImportBatch batch = batchByKey.get(batchLookupKey(equipmentId, batchEntry.getKey()));
                        return AuditSessionBatchBreakdownResponse.builder()
                                .batchId(batch != null ? batch.getId() : null)
                                .batchCode(batchEntry.getKey())
                                .scannedQuantity(batchEntry.getValue())
                                .warrantyStartedAt(batch != null ? batch.getWarrantyStartedAt() : null)
                                .warrantyExpiresAt(batch != null ? batch.getWarrantyExpiresAt() : null)
                                .contractNumber(batch != null ? batch.getContractNumber() : null)
                                .supplier(batch != null ? batch.getSupplier() : null)
                                .note(batch != null ? batch.getNote() : null)
                                .conclusionMode("REFERENCE_ONLY")
                                .build();
                    })
                    .toList();
            result.put(equipmentId, breakdowns);
        }
        return result;
    }

    private String batchLookupKey(UUID equipmentId, String batchCode) {
        return equipmentId + "::" + normalizeScanCode(batchCode);
    }

    private int countEquipmentStatus(
            List<AuditSessionEquipmentReportResponse> reports,
            String status
    ) {
        return (int) reports.stream()
                .filter(report -> Objects.equals(report.getStatus(), status))
                .count();
    }

    private int countReportScanIssues(AuditSessionScanSummaryResponse summary) {
        return summary.getUnknownCount()
                + summary.getWrongBatchCount()
                + summary.getOutOfRangeCount()
                + summary.getInvalidFormatCount()
                + summary.getInvalidTypeCount();
    }

    private int defaultInt(Integer value) {
        return value == null ? 0 : value;
    }

    private String shortBorrowCode(UUID id) {
        if (id == null) {
            return null;
        }
        String hex = id.toString().replace("-", "");
        return "#" + hex.substring(0, Math.min(8, hex.length())).toUpperCase(Locale.ROOT);
    }

    private AuditSessionScanSummaryResponse buildScanSummary(
            UUID sessionId,
            List<SerialAuditContext> serialContexts,
            List<QuantityAuditContext> quantityContexts,
            List<BatchAuditContext> legacyBatchContexts,
            List<AuditSessionScan> scans
    ) {
        Map<AuditScanResult, Long> counts = scans.stream()
                .collect(Collectors.groupingBy(
                        AuditSessionScan::getScanResult,
                        () -> new EnumMap<>(AuditScanResult.class),
                        Collectors.counting()));

        Map<UUID, List<AuditSessionScan>> scansByItemId = scans.stream()
                .filter(scan -> scan.getAuditSessionItem() != null)
                .collect(Collectors.groupingBy(scan -> scan.getAuditSessionItem().getId()));
        Map<UUID, List<AuditSessionScan>> scansByEquipmentId = scans.stream()
                .filter(scan -> scan.getEquipmentId() != null)
                .collect(Collectors.groupingBy(AuditSessionScan::getEquipmentId));

        List<AuditSessionBatchScanSummaryResponse> quantitySummaries = quantityContexts.stream()
                .sorted(Comparator.comparing(context -> context.equipment().getName()))
                .map(context -> {
                    List<AuditSessionScan> itemScans = scansByItemId.getOrDefault(
                            context.item().getId(), List.of());
                    int validCount = countResult(itemScans, AuditScanResult.VALID);
                    Integer countedQuantity = context.item().getCountedQuantity();
                    Integer missingCount = countedQuantity == null || context.item().getSystemQuantity() == null
                            ? null
                            : Math.max(0, context.item().getSystemQuantity() - countedQuantity);
                    return AuditSessionBatchScanSummaryResponse.builder()
                            .auditSessionItemId(context.item().getId())
                            .equipmentId(context.equipment().getId())
                            .equipmentName(context.equipment().getName())
                            .batchId(null)
                            .batchCode(null)
                            .systemQuantity(context.item().getSystemQuantity())
                            .batchQuantity(null)
                            .validCount(validCount)
                            .missingCount(missingCount)
                            .countedQuantity(countedQuantity)
                            .build();
                })
                .toList();

        List<AuditSessionBatchScanSummaryResponse> legacyBatchSummaries = legacyBatchContexts.stream()
                .sorted(Comparator
                        .comparing((BatchAuditContext context) -> context.equipment().getName())
                        .thenComparing(context -> context.batch().getBatchCode()))
                .map(context -> {
                    List<AuditSessionScan> itemScans = scansByItemId.getOrDefault(
                            context.item().getId(), List.of());
                    int validCount = countResult(itemScans, AuditScanResult.VALID);
                    int missingCount = countResult(itemScans, AuditScanResult.MISSING);
                    return AuditSessionBatchScanSummaryResponse.builder()
                            .auditSessionItemId(context.item().getId())
                            .equipmentId(context.equipment().getId())
                            .equipmentName(context.equipment().getName())
                            .batchId(context.batch().getId())
                            .batchCode(context.batch().getBatchCode())
                            .systemQuantity(context.item().getSystemQuantity())
                            .batchQuantity(context.batch().getQuantity())
                            .validCount(validCount)
                            .missingCount(missingCount)
                            .countedQuantity(context.item().getCountedQuantity())
                            .build();
                })
                .toList();
        List<AuditSessionBatchScanSummaryResponse> batches = new ArrayList<>();
        batches.addAll(quantitySummaries);
        batches.addAll(legacyBatchSummaries);

        int totalScannedRows = scans.stream()
                .filter(scan -> scan.getScanResult() != AuditScanResult.MISSING)
                .mapToInt(scan -> 1)
                .sum();
        Set<UUID> updatedItemIds = new HashSet<>();
        quantityContexts.stream()
                .map(QuantityAuditContext::item)
                .filter(item -> item.getCountedQuantity() != null)
                .map(AuditSessionItem::getId)
                .forEach(updatedItemIds::add);
        legacyBatchContexts.stream()
                .map(BatchAuditContext::item)
                .filter(item -> item.getCountedQuantity() != null)
                .map(AuditSessionItem::getId)
                .forEach(updatedItemIds::add);

        List<AuditSessionEquipmentScanSummaryResponse> equipments = new ArrayList<>();
        equipments.addAll(buildSerialEquipmentSummaries(serialContexts, scansByEquipmentId));
        equipments.addAll(buildQuantityEquipmentSummaries(quantityContexts, scansByEquipmentId));
        equipments.addAll(buildLegacyQuantityEquipmentSummaries(legacyBatchContexts, scansByEquipmentId));
        equipments.sort(Comparator.comparing(
                AuditSessionEquipmentScanSummaryResponse::getEquipmentName,
                Comparator.nullsLast(String::compareTo)));

        return AuditSessionScanSummaryResponse.builder()
                .sessionId(sessionId)
                .totalScannedRows(totalScannedRows)
                .validCount(getCount(counts, AuditScanResult.VALID))
                .duplicateCount(getCount(counts, AuditScanResult.DUPLICATE))
                .missingCount(getCount(counts, AuditScanResult.MISSING))
                .unknownCount(getCount(counts, AuditScanResult.UNKNOWN))
                .wrongBatchCount(getCount(counts, AuditScanResult.WRONG_BATCH))
                .outOfRangeCount(getCount(counts, AuditScanResult.OUT_OF_RANGE))
                .invalidFormatCount(getCount(counts, AuditScanResult.INVALID_FORMAT))
                .invalidTypeCount(getCount(counts, AuditScanResult.INVALID_TYPE))
                .updatedItemCount(updatedItemIds.size())
                .batches(batches)
                .equipments(equipments)
                .build();
    }

    private List<AuditSessionEquipmentScanSummaryResponse> buildSerialEquipmentSummaries(
            List<SerialAuditContext> serialContexts,
            Map<UUID, List<AuditSessionScan>> scansByEquipmentId
    ) {
        Map<UUID, List<SerialAuditContext>> contextsByEquipment = serialContexts.stream()
                .collect(Collectors.groupingBy(
                        context -> context.equipment().getId(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        return contextsByEquipment.values().stream()
                .map(contexts -> {
                    Equipment equipment = contexts.getFirst().equipment();
                    List<AuditSessionScan> equipmentScans = scansByEquipmentId.getOrDefault(
                            equipment.getId(), List.of());
                    int autoConfirmedCount = (int) contexts.stream()
                            .filter(context -> !context.requiredToScan())
                            .count();
                    int expectedQuantity = contexts.size() - autoConfirmedCount;
                    int foundItemCount = (int) contexts.stream()
                            .filter(SerialAuditContext::requiredToScan)
                            .map(SerialAuditContext::item)
                            .filter(item -> Boolean.TRUE.equals(item.getIsFound()))
                            .count();
                    int validScanCount = countResult(equipmentScans, AuditScanResult.VALID);
                    int validCount = Math.max(validScanCount, foundItemCount);
                    int countedQuantity = validCount;
                    Integer missingCount;
                    if (expectedQuantity == 0) {
                        missingCount = 0;
                    } else if (equipmentScans.isEmpty() && foundItemCount == 0) {
                        missingCount = null;
                    } else {
                        int importedMissingCount = countResult(equipmentScans, AuditScanResult.MISSING);
                        missingCount = importedMissingCount > 0
                                ? importedMissingCount
                                : Math.max(0, expectedQuantity - countedQuantity);
                    }
                    int duplicateCount = countResult(equipmentScans, AuditScanResult.DUPLICATE);
                    int wrongBatchCount = countResult(equipmentScans, AuditScanResult.WRONG_BATCH);
                    int outOfRangeCount = countResult(equipmentScans, AuditScanResult.OUT_OF_RANGE);
                    int invalidFormatCount = countResult(equipmentScans, AuditScanResult.INVALID_FORMAT);
                    int invalidTypeCount = countResult(equipmentScans, AuditScanResult.INVALID_TYPE);

                    return AuditSessionEquipmentScanSummaryResponse.builder()
                            .equipmentId(equipment.getId())
                            .equipmentName(equipment.getName())
                            .managementType(ManagementType.BY_SERIAL)
                            .auditSessionItemIds(contexts.stream()
                                    .map(context -> context.item().getId())
                                    .toList())
                            .expectedQuantity(expectedQuantity)
                            .countedQuantity(countedQuantity)
                            .autoConfirmedCount(autoConfirmedCount)
                            .validCount(validCount)
                            .duplicateCount(duplicateCount)
                            .missingCount(missingCount)
                            .wrongBatchCount(wrongBatchCount)
                            .outOfRangeCount(outOfRangeCount)
                            .invalidFormatCount(invalidFormatCount)
                            .invalidTypeCount(invalidTypeCount)
                            .status(resolvePreviewStatus(
                                    expectedQuantity,
                                    countedQuantity,
                                    missingCount,
                                    duplicateCount,
                                    wrongBatchCount,
                                    outOfRangeCount,
                                    invalidFormatCount,
                                    invalidTypeCount,
                                    expectedQuantity > 0 && equipmentScans.isEmpty() && foundItemCount == 0))
                            .build();
                })
                .toList();
    }

    private List<AuditSessionEquipmentScanSummaryResponse> buildQuantityEquipmentSummaries(
            List<QuantityAuditContext> quantityContexts,
            Map<UUID, List<AuditSessionScan>> scansByEquipmentId
    ) {
        return quantityContexts.stream()
                .map(context -> {
                    AuditSessionItem item = context.item();
                    Equipment equipment = context.equipment();
                    List<AuditSessionScan> equipmentScans = scansByEquipmentId.getOrDefault(
                            equipment.getId(), List.of());
                    Integer expectedQuantity = item.getSystemQuantity();
                    Integer countedQuantity = item.getCountedQuantity();
                    Integer missingCount = countedQuantity == null || expectedQuantity == null
                            ? null
                            : Math.max(0, expectedQuantity - countedQuantity);
                    int validCount = countResult(equipmentScans, AuditScanResult.VALID);
                    int duplicateCount = countResult(equipmentScans, AuditScanResult.DUPLICATE);
                    int wrongBatchCount = countResult(equipmentScans, AuditScanResult.WRONG_BATCH);
                    int outOfRangeCount = countResult(equipmentScans, AuditScanResult.OUT_OF_RANGE);
                    int invalidFormatCount = countResult(equipmentScans, AuditScanResult.INVALID_FORMAT);
                    int invalidTypeCount = countResult(equipmentScans, AuditScanResult.INVALID_TYPE);

                    return AuditSessionEquipmentScanSummaryResponse.builder()
                            .equipmentId(equipment.getId())
                            .equipmentName(equipment.getName())
                            .managementType(ManagementType.BY_QUANTITY)
                            .auditSessionItemIds(List.of(item.getId()))
                            .expectedQuantity(expectedQuantity)
                            .countedQuantity(countedQuantity)
                            .autoConfirmedCount(0)
                            .validCount(validCount)
                            .duplicateCount(duplicateCount)
                            .missingCount(missingCount)
                            .wrongBatchCount(wrongBatchCount)
                            .outOfRangeCount(outOfRangeCount)
                            .invalidFormatCount(invalidFormatCount)
                            .invalidTypeCount(invalidTypeCount)
                            .status(resolvePreviewStatus(
                                    expectedQuantity,
                                    countedQuantity,
                                    missingCount,
                                    duplicateCount,
                                    wrongBatchCount,
                                    outOfRangeCount,
                                    invalidFormatCount,
                                    invalidTypeCount,
                                    countedQuantity == null && equipmentScans.isEmpty()))
                            .build();
                })
                .toList();
    }

    private List<AuditSessionEquipmentScanSummaryResponse> buildLegacyQuantityEquipmentSummaries(
            List<BatchAuditContext> legacyBatchContexts,
            Map<UUID, List<AuditSessionScan>> scansByEquipmentId
    ) {
        Map<UUID, List<BatchAuditContext>> contextsByEquipment = legacyBatchContexts.stream()
                .collect(Collectors.groupingBy(
                        context -> context.equipment().getId(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        return contextsByEquipment.values().stream()
                .map(contexts -> {
                    Equipment equipment = contexts.getFirst().equipment();
                    List<AuditSessionScan> equipmentScans = scansByEquipmentId.getOrDefault(
                            equipment.getId(), List.of());
                    Integer expectedQuantity = contexts.stream()
                            .map(BatchAuditContext::item)
                            .map(AuditSessionItem::getSystemQuantity)
                            .filter(Objects::nonNull)
                            .reduce(0, Integer::sum);
                    boolean anyCounted = contexts.stream()
                            .map(BatchAuditContext::item)
                            .anyMatch(item -> item.getCountedQuantity() != null);
                    Integer countedQuantity = anyCounted
                            ? contexts.stream()
                                    .map(BatchAuditContext::item)
                                    .map(AuditSessionItem::getCountedQuantity)
                                    .filter(Objects::nonNull)
                                    .reduce(0, Integer::sum)
                            : null;
                    Integer missingCount = anyCounted
                            ? countResult(equipmentScans, AuditScanResult.MISSING)
                            : null;
                    int validCount = countResult(equipmentScans, AuditScanResult.VALID);
                    int duplicateCount = countResult(equipmentScans, AuditScanResult.DUPLICATE);
                    int wrongBatchCount = countResult(equipmentScans, AuditScanResult.WRONG_BATCH);
                    int outOfRangeCount = countResult(equipmentScans, AuditScanResult.OUT_OF_RANGE);
                    int invalidFormatCount = countResult(equipmentScans, AuditScanResult.INVALID_FORMAT);
                    int invalidTypeCount = countResult(equipmentScans, AuditScanResult.INVALID_TYPE);

                    return AuditSessionEquipmentScanSummaryResponse.builder()
                            .equipmentId(equipment.getId())
                            .equipmentName(equipment.getName())
                            .managementType(ManagementType.BY_QUANTITY)
                            .auditSessionItemIds(contexts.stream()
                                    .map(context -> context.item().getId())
                                    .toList())
                            .expectedQuantity(expectedQuantity)
                            .countedQuantity(countedQuantity)
                            .autoConfirmedCount(0)
                            .validCount(validCount)
                            .duplicateCount(duplicateCount)
                            .missingCount(missingCount)
                            .wrongBatchCount(wrongBatchCount)
                            .outOfRangeCount(outOfRangeCount)
                            .invalidFormatCount(invalidFormatCount)
                            .invalidTypeCount(invalidTypeCount)
                            .status(resolvePreviewStatus(
                                    expectedQuantity,
                                    countedQuantity,
                                    missingCount,
                                    duplicateCount,
                                    wrongBatchCount,
                                    outOfRangeCount,
                                    invalidFormatCount,
                                    invalidTypeCount,
                                    !anyCounted && equipmentScans.isEmpty()))
                            .build();
                })
                .toList();
    }

    private String resolvePreviewStatus(
            Integer expectedQuantity,
            Integer countedQuantity,
            Integer missingCount,
            int duplicateCount,
            int wrongBatchCount,
            int outOfRangeCount,
            int invalidFormatCount,
            int invalidTypeCount,
            boolean notImported
    ) {
        if (notImported) {
            return "NOT_IMPORTED";
        }
        int reviewIssues = wrongBatchCount
                + outOfRangeCount
                + invalidFormatCount
                + invalidTypeCount;
        if (reviewIssues > 0) {
            return "NEEDS_REVIEW";
        }
        if (countedQuantity == null) {
            return "NOT_IMPORTED";
        }

        int expected = expectedQuantity == null ? 0 : expectedQuantity;
        if ((missingCount != null && missingCount > 0) || countedQuantity < expected) {
            return "SHORTAGE";
        }
        if (countedQuantity > expected) {
            return "SURPLUS";
        }
        return "MATCHED";
    }

    private int countResult(List<AuditSessionScan> scans, AuditScanResult result) {
        return (int) scans.stream()
                .filter(scan -> scan.getScanResult() == result)
                .count();
    }

    private int getCount(Map<AuditScanResult, Long> counts, AuditScanResult result) {
        return counts.getOrDefault(result, 0L).intValue();
    }

    private AuditSessionScanResultResponse toScanResultResponse(
            AuditSessionScan scan,
            Map<UUID, String> equipmentNameCache
    ) {
        UUID itemId = scan.getAuditSessionItem() != null ? scan.getAuditSessionItem().getId() : null;
        UUID equipmentId = scan.getEquipmentId();
        return AuditSessionScanResultResponse.builder()
                .id(scan.getId())
                .auditSessionItemId(itemId)
                .equipmentId(equipmentId)
                .equipmentName(equipmentId != null ? equipmentNameCache.get(equipmentId) : null)
                .labelNo(scan.getLabelNo())
                .labelCode(scan.getLabelCode())
                .scanResult(scan.getScanResult())
                .scannedAt(scan.getScannedAt())
                .build();
    }

    private void setCell(Row row, int columnIndex, String value, CellStyle style) {
        Cell cell = row.createCell(columnIndex);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private void setCell(Row row, int columnIndex, Integer value, CellStyle style) {
        Cell cell = row.createCell(columnIndex);
        if (value != null) {
            cell.setCellValue(value);
        }
        cell.setCellStyle(style);
    }

    private String formatAuditExcelDateTime(OffsetDateTime value) {
        return value == null ? null : AUDIT_EXCEL_DATE_TIME_FORMAT.format(value);
    }

    private record SerialAuditContext(
            AuditSessionItem item,
            Equipment equipment
    ) {
        String scanCode() {
            return item.getSkuCode();
        }

        boolean requiredToScan() {
            return !item.isAutoConfirmed();
        }
    }

    private record QuantityAuditContext(
            AuditSessionItem item,
            Equipment equipment
    ) {
    }

    private record BatchAuditContext(
            AuditSessionItem item,
            ImportBatch batch,
            Equipment equipment
    ) {
        int sequenceWidth() {
            return Math.max(4, String.valueOf(batch.getQuantity()).length());
        }

        String formatLabelNo(int sequence) {
            return String.format("%0" + sequenceWidth() + "d", sequence);
        }

        String labelCode(int sequence) {
            return batch.getBatchCode() + "-" + formatLabelNo(sequence);
        }
    }

    private record ParsedLabelCode(String batchCode, String labelNo) {
    }

    private record ScanClassification(AuditSessionScan scan) {
    }

    /**
     * Hoàn tất các item BY_QUANTITY.
     *
     * <p>Phiếu mới từ Phase 2 dùng 1 item / equipment và cập nhật tổng thiết bị.
     * Nhánh batch vẫn được giữ để các phiếu cũ đã tạo theo lô có thể complete bình thường.</p>
     */
    private void handleByQuantityComplete(
            AuditSession session,
            List<AuditSessionItem> byQuantityItems,
            UUID adminId
    ) {
        if (byQuantityItems.isEmpty()) return;

        Map<UUID, Integer> equipmentDeltas = new HashMap<>();

        for (AuditSessionItem item : byQuantityItems) {
            if (item.getCountedQuantity() == null) continue;

            if (item.getBatchId() == null) {
                int systemQuantity = resolveQuantityItemSystemQuantity(item);
                int delta = item.getCountedQuantity() - systemQuantity;
                if (delta == 0) continue;
                if (delta > 0) {
                    throw new BadRequestException(
                            "Số lượng kiểm kê BY_QUANTITY không được vượt quá số lượng cần có trong kho. "
                                    + "Hệ thống không tự động cộng tồn từ phiếu kiểm kê.");
                }

                equipmentDeltas.merge(item.getEquipmentId(), delta, Integer::sum);
                log.info("BY_QUANTITY equipment total audit: equipmentId={}, counted={}, system={}, delta={}",
                        item.getEquipmentId(), item.getCountedQuantity(), systemQuantity, delta);
                continue;
            }

            ImportBatch batch = importBatchRepository.findByIdWithLock(item.getBatchId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Không tìm thấy lô nhập: " + item.getBatchId()));

            int counted = item.getCountedQuantity();
            if (counted > batch.getQuantity()) {
                throw new BadRequestException(
                        "Số lượng đếm được của lô " + batch.getBatchCode()
                                + " không được vượt quá số lượng nhập ban đầu.");
            }

            int systemQuantity = item.getSystemQuantity() != null
                    ? item.getSystemQuantity()
                    : batch.getUsableQuantity();
            int delta = counted - systemQuantity;
            if (delta == 0) continue;

            batch.setUsableQuantity(counted);
            if (delta < 0) {
                batch.setLostQuantity(batch.getLostQuantity() + Math.abs(delta));
            } else {
                batch.setLostQuantity(Math.max(0, batch.getLostQuantity() - delta));
            }
            importBatchRepository.save(batch);

            equipmentDeltas.merge(item.getEquipmentId(), delta, Integer::sum);
            log.info("BY_QUANTITY batch audit: batch={}, counted={}, system={}, delta={}",
                    batch.getBatchCode(), counted, systemQuantity, delta);
        }

        for (Map.Entry<UUID, Integer> entry : equipmentDeltas.entrySet()) {
            int totalDelta = entry.getValue();
            if (totalDelta == 0) continue;

            Equipment equipment = equipmentRepository.findByIdWithLock(entry.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Không tìm thấy thiết bị: " + entry.getKey()));

            int previousQty = equipment.getTotalQuantity();
            int newQty = previousQty + totalDelta;
            int newAvailable = Math.max(0, Math.min(equipment.getAvailableQuantity() + totalDelta, newQty));

            equipment.setTotalQuantity(newQty);
            equipment.setAvailableQuantity(newAvailable);
            equipmentRepository.save(equipment);

            EquipmentAudit audit = EquipmentAudit.builder()
                    .equipment(equipment)
                    .previousQty(previousQty)
                    .newQty(newQty)
                    .reason("Kiểm kê định kỳ theo số lượng trong kho — phiếu: " + session.getName()
                            + " (delta=" + totalDelta + ")")
                    .createdBy(adminId)
                    .sessionId(session.getId())
                    .build();
            auditRepository.save(audit);

            log.info("BY_QUANTITY equipment aggregate audit: equipmentId={}, delta={}, newQty={}",
                    entry.getKey(), totalDelta, newQty);
        }
    }

    private void handleBySerialComplete(UUID sessionId, UUID equipmentId,
                                        String sessionName, UUID adminId,
                                        Set<String> confirmedLostSkuCodes) {
        if (confirmedLostSkuCodes == null || confirmedLostSkuCodes.isEmpty()) {
            return;
        }

        List<AuditSessionItem> allSerialItems = itemRepository
                .findBySerialItemsBySessionAndEquipment(sessionId, equipmentId);

        List<AuditSessionItem> confirmedLostItems = allSerialItems.stream()
                .filter(item -> confirmedLostSkuCodes.contains(normalizeScanCode(item.getSkuCode())))
                .toList();

        if (confirmedLostItems.isEmpty()) return;

        Equipment equipment = equipmentRepository.findByIdWithLock(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy thiết bị: " + equipmentId));

        int previousQty = equipment.getTotalQuantity();
        int availableDelta = 0;
        int actualLostCount = 0;
        int skippedStatusChangedCount = 0;

        for (AuditSessionItem lostItem : confirmedLostItems) {
            EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(lostItem.getSkuId())
                    .orElse(null);
            if (sku == null || sku.getStatus() == SkuStatus.LOST) continue;

            SkuStatus fromStatus = sku.getStatus();
            if (fromStatus != SkuStatus.AVAILABLE) {
                skippedStatusChangedCount++;
                log.warn("Skip marking SKU {} as LOST because it is no longer AVAILABLE. Current status is {} (audit session {})",
                        sku.getSkuCode(), fromStatus, sessionId);
                continue;
            }

            actualLostCount++;
            availableDelta--;

            sku.setStatus(SkuStatus.LOST);
            skuRepository.save(sku);

            skuLogService.logStatusChange(
                    sku,
                    fromStatus,
                    SkuStatus.LOST,
                    adminId,
                    SkuLogSource.AUDIT_LOST,
                    "Kiểm kê định kỳ — Admin xác nhận mất trong phiếu: " + sessionName
            );

            log.info("SKU {} {} → LOST (audit session)", sku.getSkuCode(), fromStatus);
        }

        if (actualLostCount == 0) {
            if (skippedStatusChangedCount > 0) {
                log.warn("BY_SERIAL audit complete skipped {} confirmed SKU(s) because current status is not AVAILABLE: equipmentId={}",
                        skippedStatusChangedCount, equipmentId);
            }
            return;
        }

        int newTotalQty = previousQty - actualLostCount;
        int newAvailableQty = Math.max(0, equipment.getAvailableQuantity() + availableDelta);
        equipment.setTotalQuantity(newTotalQty);
        equipment.setAvailableQuantity(newAvailableQty);
        equipmentRepository.save(equipment);

        EquipmentAudit audit = EquipmentAudit.builder()
                .equipment(equipment)
                .previousQty(previousQty)
                .newQty(newTotalQty)
                .reason("Kiểm kê định kỳ — Admin xác nhận mất trong phiếu: " + sessionName
                        + " (" + actualLostCount + " SKU)")
                .createdBy(adminId)
                .sessionId(sessionId)
                .build();
        auditRepository.save(audit);

        log.info("BY_SERIAL audit: equipmentId={}, actualLostCount={}, skippedStatusChanged={}, newQty={}",
                equipmentId, actualLostCount, skippedStatusChangedCount, newTotalQty);
    }

    /**
     * Guard các filter chưa hỗ trợ khi tạo phiếu.
     */
    private void validateCreateFilters(CreateAuditSessionRequest request) {
        if (request.getBatchId() == null) {
            return;
        }
        throw new BadRequestException(
                "Phiếu kiểm kê BY_QUANTITY Phase 2 kiểm theo tổng thiết bị, không hỗ trợ batchId khi tạo phiếu.");
    }

    private List<UUID> normalizeRequestedEquipmentIds(CreateAuditSessionRequest request) {
        List<UUID> equipmentIds = request.getEquipmentIds() == null
                ? List.of()
                : request.getEquipmentIds().stream()
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList();

        if (request.getEquipmentId() != null && !equipmentIds.isEmpty()) {
            throw new BadRequestException("Chỉ gửi equipmentId hoặc equipmentIds, không gửi đồng thời.");
        }

        if (request.getEquipmentId() != null) {
            return List.of(request.getEquipmentId());
        }
        return equipmentIds;
    }

    /**
     * Query equipment theo AuditScope — dùng query thẳng trong repository,
     * không load toàn bộ rồi filter trong Java.
     */
    private List<Equipment> queryEquipmentByScope(
            CreateAuditSessionRequest request,
            List<UUID> requestedEquipmentIds) {
        ManagementType managementType = switch (request.getScope()) {
            case ALL -> null;
            case BY_SERIAL -> ManagementType.BY_SERIAL;
            case BY_QUANTITY -> ManagementType.BY_QUANTITY;
        };
        if (!requestedEquipmentIds.isEmpty()) {
            List<Equipment> equipments = equipmentRepository.findAuditCandidatesByIds(
                    managementType,
                    request.getCategoryId(),
                    requestedEquipmentIds);
            validateAllRequestedEquipmentsMatched(requestedEquipmentIds, equipments);
            return equipments;
        }
        return equipmentRepository.findAuditCandidates(
                managementType,
                request.getCategoryId(),
                null);
    }

    private void validateAllRequestedEquipmentsMatched(List<UUID> requestedEquipmentIds, List<Equipment> equipments) {
        Set<UUID> foundIds = equipments.stream()
                .map(Equipment::getId)
                .collect(Collectors.toSet());

        List<UUID> invalidIds = requestedEquipmentIds.stream()
                .filter(id -> !foundIds.contains(id))
                .toList();
        if (!invalidIds.isEmpty()) {
            throw new BadRequestException(
                    "Một số thiết bị không tồn tại, đã bị xóa hoặc không phù hợp scope/danh mục: "
                            + previewIds(invalidIds));
        }
    }

    private String previewIds(List<UUID> ids) {
        int previewSize = Math.min(ids.size(), 10);
        String preview = ids.subList(0, previewSize).stream()
                .map(UUID::toString)
                .collect(Collectors.joining(", "));
        if (ids.size() > previewSize) {
            return preview + ", ...";
        }
        return preview;
    }

    /**
     * Tạo AuditSessionItem cho thiết bị BY_QUANTITY.
     * Phase 3: một row / equipment, batchId = null, systemQuantity = số lượng dự kiến trong kho.
     */
    private List<AuditSessionItem> buildByQuantityItems(UUID sessionId, Equipment equipment) {
        if (equipment.getTotalQuantity() <= 0) {
            return List.of();
        }

        int expectedWarehouseQuantity = resolveExpectedWarehouseQuantity(equipment);
        return List.of(AuditSessionItem.builder()
                .sessionId(sessionId)
                .equipmentId(equipment.getId())
                .systemQuantity(expectedWarehouseQuantity)
                .build());
    }

    private int resolveExpectedWarehouseQuantity(Equipment equipment) {
        int handedOverOutstanding = borrowRequestDetailRepository
                .sumHandedOverOutstandingQuantity(equipment.getId());
        int expectedWarehouseQuantity = Math.max(0, equipment.getTotalQuantity() - handedOverOutstanding);
        if (handedOverOutstanding > 0) {
            log.info("BY_QUANTITY expected warehouse snapshot: equipmentId={}, total={}, handedOverOutstanding={}, expected={}",
                    equipment.getId(), equipment.getTotalQuantity(), handedOverOutstanding, expectedWarehouseQuantity);
        }
        return expectedWarehouseQuantity;
    }

    private int resolveQuantityItemSystemQuantity(AuditSessionItem item) {
        if (item.getSystemQuantity() != null) {
            return item.getSystemQuantity();
        }
        Equipment equipment = equipmentRepository.findById(item.getEquipmentId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy thiết bị: " + item.getEquipmentId()));
        return equipment.getTotalQuantity();
    }

    /**
     * Tạo AuditSessionItem cho từng SKU trong phạm vi kiểm kê kho.
     * AVAILABLE/RESERVED vẫn ở trong kho nên cần scan.
     * Chỉ BORROWED đã bàn giao ra ngoài kho mới được auto-confirm.
     * DAMAGED/MAINTENANCE/LOST không thuộc phạm vi kiểm kê kho khả dụng.
     */
    private List<AuditSessionItem> buildBySerialItems(UUID sessionId, Equipment equipment) {
        List<EquipmentSku> skus = skuRepository
                .findByEquipmentIdAndStatusIn(equipment.getId(), SERIAL_AUDIT_SCOPE_STATUSES);

        return skus.stream().map(sku -> {
            boolean autoConfirmed = sku.getStatus() == SkuStatus.BORROWED;
            return AuditSessionItem.builder()
                    .sessionId(sessionId)
                    .equipmentId(equipment.getId())
                    .skuId(sku.getId())
                    .skuCode(sku.getSkuCode())
                    .isFound(autoConfirmed ? true : null)
                    .isAutoConfirmed(autoConfirmed)
                    .build();
        }).toList();
    }

    /**
     * Guard: chỉ cho phép thao tác khi phiếu IN_PROGRESS.
     */
    private void assertInProgress(AuditSession session) {
        if (session.getStatus() != AuditSessionStatus.IN_PROGRESS) {
            throw new ConflictException(
                    "Phiếu kiểm kê đang ở trạng thái " + session.getStatus()
                            + ", không thể tiếp tục thao tác.");
        }
    }

    private AuditSession getSessionOrThrow(UUID sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy phiếu kiểm kê: " + sessionId));
    }

    /**
     * Lấy UUID Admin đang đăng nhập từ SecurityContext.
     */
    private UUID getCurrentUserId() {
        try {
            String email = SecurityContextHolder.getContext().getAuthentication().getName();
            return userRepository.findByEmail(email)
                    .map(User::getId)
                    .orElse(null);
        } catch (Exception e) {
            log.warn("Không thể lấy thông tin người dùng: {}", e.getMessage());
            return null;
        }
    }

    // ────────────────────────────────────────────────────────────────────────
    // Mapping helpers
    // ────────────────────────────────────────────────────────────────────────

    private AuditSessionResponse toSessionResponse(AuditSession session) {
        String createdByName = null;
        if (session.getCreatedBy() != null) {
            createdByName = userRepository.findById(session.getCreatedBy())
                    .map(u -> u.getFullName() != null ? u.getFullName() : u.getEmail())
                    .orElse("Unknown");
        }
        String cancelledByName = null;
        if (session.getCancelledBy() != null) {
            cancelledByName = userRepository.findById(session.getCancelledBy())
                    .map(u -> u.getFullName() != null ? u.getFullName() : u.getEmail())
                    .orElse("Unknown");
        }

        // Fix 3: 1 query duy nhất thay vì 4 COUNT riêng lẻ
        var stats = itemRepository.countStatsBySessionId(session.getId());

        return AuditSessionResponse.builder()
                .id(session.getId())
                .name(session.getName())
                .notes(session.getNotes())
                .scope(session.getScope())
                .status(session.getStatus())
                .createdByName(createdByName)
                .cancelledByName(cancelledByName)
                .createdAt(session.getCreatedAt())
                .completedAt(session.getCompletedAt())
                .cancelledAt(session.getCancelledAt())
                .totalItems(stats.getTotalItems())
                .foundItems(stats.getFoundItems())
                .pendingItems(stats.getPendingItems())
                .autoConfirmedItems(stats.getAutoConfirmedItems())
                .build();
    }

    /**
     * Fix 4: Mapping với nameCache — dùng cho A3 (nhiều items, 1 query trước đó).
     */
    private AuditSessionItemResponse toItemResponse(AuditSessionItem item, boolean alreadyConfirmed,
                                                    Map<UUID, String> nameCache,
                                                    Map<UUID, String> batchCodeCache) {
        String equipmentName = nameCache.getOrDefault(item.getEquipmentId(), "Unknown");
        String batchCode = item.getBatchId() != null ? batchCodeCache.get(item.getBatchId()) : null;

        Integer delta = null;
        if (item.getSkuId() == null && item.getCountedQuantity() != null
                && item.getSystemQuantity() != null) {
            delta = item.getCountedQuantity() - item.getSystemQuantity();
        }

        return AuditSessionItemResponse.builder()
                .id(item.getId())
                .equipmentId(item.getEquipmentId())
                .equipmentName(equipmentName)
                .batchId(item.getBatchId())
                .batchCode(batchCode)
                .skuId(item.getSkuId())
                .skuCode(item.getSkuCode())
                .isFound(item.getIsFound())
                .isAutoConfirmed(item.isAutoConfirmed())
                .alreadyConfirmed(alreadyConfirmed)
                .systemQuantity(item.getSystemQuantity())
                .countedQuantity(item.getCountedQuantity())
                .delta(delta)
                .updatedAt(item.getUpdatedAt())
                .build();
    }

    /**
     * Overload — dùng cho A4/A5 khi chỉ có 1 item, tránh truyền cache không cần thiết.
     */
    private AuditSessionItemResponse toItemResponse(AuditSessionItem item, boolean alreadyConfirmed) {
        String equipmentName = equipmentRepository.findById(item.getEquipmentId())
                .map(Equipment::getName).orElse("Unknown");
        Map<UUID, String> batchCodeCache = Map.of();
        if (item.getBatchId() != null) {
            batchCodeCache = importBatchRepository.findById(item.getBatchId())
                    .map(batch -> Map.of(batch.getId(), batch.getBatchCode()))
                    .orElse(Map.of());
        }
        return toItemResponse(
                item,
                alreadyConfirmed,
                Map.of(item.getEquipmentId(), equipmentName),
                batchCodeCache);
    }
}
