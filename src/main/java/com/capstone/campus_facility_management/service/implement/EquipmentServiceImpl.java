package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.RepairItemResult;
import com.capstone.campus_facility_management.common.enums.BulkImportRowStatus;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.CreateEquipmentRequest;
import com.capstone.campus_facility_management.dto.request.ImportStockRequest;
import com.capstone.campus_facility_management.dto.request.PrintLabelsRequest;
import com.capstone.campus_facility_management.dto.request.UpdateEquipmentRequest;
import com.capstone.campus_facility_management.dto.request.UpdateSkuStatusRequest;
import com.capstone.campus_facility_management.dto.request.UpdateSkuWarrantyRequest;
import com.capstone.campus_facility_management.dto.request.ParsedEquipmentImportRow;
import com.capstone.campus_facility_management.dto.response.BrandResponse;
import com.capstone.campus_facility_management.dto.response.CategoryResponse;
import com.capstone.campus_facility_management.dto.response.EquipmentResponse;
import com.capstone.campus_facility_management.dto.response.EquipmentSkuResponse;
import com.capstone.campus_facility_management.dto.response.ImportStockResponse;
import com.capstone.campus_facility_management.dto.response.InventoryStatsResponse;
import com.capstone.campus_facility_management.dto.response.BulkImportResponse;
import com.capstone.campus_facility_management.dto.response.BulkImportRowResult;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentBrand;
import com.capstone.campus_facility_management.entity.EquipmentCategory;
import com.capstone.campus_facility_management.exception.BadRequestException;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
import com.capstone.campus_facility_management.utils.ExcelTemplateGuideBuilder;
import com.capstone.campus_facility_management.repository.BorrowRequestDetailRepository;
import com.capstone.campus_facility_management.repository.EquipmentAuditRepository;
import com.capstone.campus_facility_management.repository.EquipmentBrandRepository;
import com.capstone.campus_facility_management.repository.EquipmentCategoryRepository;
import com.capstone.campus_facility_management.repository.EquipmentRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuRepository;
import com.capstone.campus_facility_management.repository.UserRepository;
import com.capstone.campus_facility_management.repository.EquipmentSkuLogRepository;
import com.capstone.campus_facility_management.service.CloudinaryService;
import com.capstone.campus_facility_management.service.EquipmentService;
import com.capstone.campus_facility_management.service.EquipmentSkuLogService;
import com.capstone.campus_facility_management.service.ExcelEquipmentImportParser;
import com.capstone.campus_facility_management.service.SupabaseStorageService;
import com.capstone.campus_facility_management.common.enums.SkuLogSource;
import com.capstone.campus_facility_management.entity.User;
import com.capstone.campus_facility_management.entity.ImportBatch;
import com.capstone.campus_facility_management.repository.ImportBatchRepository;
import com.capstone.campus_facility_management.dto.response.ImportBatchResponse;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EquipmentServiceImpl implements EquipmentService {

    private final EquipmentRepository equipmentRepository;
    private final EquipmentCategoryRepository categoryRepository;
    private final EquipmentBrandRepository brandRepository;
    private final EquipmentSkuRepository skuRepository;
    private final EquipmentAuditRepository auditRepository;
    private final CloudinaryService cloudinaryService;
    private final SupabaseStorageService supabaseStorageService;
    private final EquipmentSkuLogService skuLogService;
    private final UserRepository userRepository;
    private final EquipmentSkuLogRepository skuLogRepository;
    private final ImportBatchRepository importBatchRepository;
    private final BorrowRequestDetailRepository borrowRequestDetailRepository;
    private final BorrowInventoryHelper borrowInventoryHelper;
    private final ExcelEquipmentImportParser excelEquipmentImportParser;

    @Value("${supabase.bucket.warranty:warranty-docs}")
    private String warrantyBucket;

    // ─────────────────────────────────────────────────────────
    // API #11 — GET ALL (filter + page + sort)
    // ─────────────────────────────────────────────────────────
    @Override
    public Page<EquipmentResponse> getAllEquipments(
            UUID categoryId,
            UUID brandId,
            String keyword,
            ManagementType managementType,
            Pageable pageable) {

        Specification<Equipment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // @SQLRestriction("deleted_at IS NULL") trên entity đã tự lo filter soft
            // delete.
            // Không thêm predicate deletedAt ở đây để tránh duplicate WHERE clause.

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (brandId != null) {
                predicates.add(cb.equal(root.get("brand").get("id"), brandId));
            }
            // keyword: null check ở Java → PostgreSQL không nhận null trong LIKE
            if (keyword != null && !keyword.isBlank()) {
                predicates.add(cb.like(
                        cb.lower(root.get("name")),
                        "%" + keyword.toLowerCase() + "%"));
            }
            if (managementType != null) {
                predicates.add(cb.equal(root.get("managementType"), managementType));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return equipmentRepository.findAll(spec, pageable).map(this::toResponse);
    }

    // ─────────────────────────────────────────────────────────
    // GET /availability — danh sách thiết bị kèm remainingInWindow
    // ─────────────────────────────────────────────────────────
    @Override
    public Page<EquipmentResponse> getEquipmentsAvailability(
            UUID categoryId,
            UUID brandId,
            String keyword,
            ManagementType managementType,
            OffsetDateTime borrowDate,
            OffsetDateTime returnDate,
            Pageable pageable) {

        Specification<Equipment> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (categoryId != null) predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            if (brandId != null) predicates.add(cb.equal(root.get("brand").get("id"), brandId));
            if (keyword != null && !keyword.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("name")), "%" + keyword.toLowerCase() + "%"));
            }
            if (managementType != null) predicates.add(cb.equal(root.get("managementType"), managementType));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return equipmentRepository.findAll(spec, pageable).map(equipment -> {
            OffsetDateTime borrowMinute = BorrowTimeWindowUtil.truncateToMinute(borrowDate);
            OffsetDateTime returnMinute = BorrowTimeWindowUtil.truncateToMinute(returnDate);
            int overlapping = borrowRequestDetailRepository.sumOverlappingDemand(
                    equipment.getId(), borrowMinute, returnMinute, null);

            // Usable capacity excludes DAMAGED/LOST (BY_SERIAL via SKU status;
            // BY_QUANTITY via availableQuantity + physically outstanding).
            int capacity = borrowInventoryHelper.usableCapacity(equipment);
            int remaining = Math.max(0, capacity - overlapping);
            return toResponseWithAvailability(equipment, remaining);
        });
    }

    // ─────────────────────────────────────────────────────────
    // API #12 — GET BY ID
    // ─────────────────────────────────────────────────────────
    @Override
    public EquipmentResponse getEquipmentById(UUID id) {
        return toResponse(findOrThrow(id));
    }

    // ─────────────────────────────────────────────────────────
    // API #13 — CREATE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public EquipmentResponse createEquipment(CreateEquipmentRequest request) {
        EquipmentCategory category = resolveCategory(request.getCategoryId());
        EquipmentBrand brand = resolveBrand(request.getBrandId());

        Equipment equipment = Equipment.builder()
                .name(request.getName().trim())
                .description(request.getDescription())
                .imageUrl(normalizeNullable(request.getImageUrl()))
                .category(category)
                .brand(brand)
                .managementType(request.getManagementType())
                .totalQuantity(0)
                .availableQuantity(0)
                .build();

        equipmentRepository.save(equipment);
        log.info("Created equipment [{}]: {}", equipment.getId(), equipment.getName());
        return toResponse(equipment);
    }

    // ─────────────────────────────────────────────────────────
    // API #14 — UPDATE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public EquipmentResponse updateEquipment(UUID id, UpdateEquipmentRequest request) {
        Equipment equipment = findOrThrow(id);

        // Guard: chỉ cho đổi managementType khi chưa có SKU nào trong kho
        if (request.getManagementType() != null
                && !request.getManagementType().equals(equipment.getManagementType())) {
            if (skuRepository.existsByEquipmentId(id)) {
                throw new ConflictException(
                        "Cannot change management type: equipment already has SKUs in stock.");
            }
            equipment.setManagementType(request.getManagementType());
        }

        // Partial update: chỉ ghi đè field nào client gửi (null = giữ nguyên)
        if (request.getName() != null) {
            equipment.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            equipment.setDescription(request.getDescription());
        }
        if (request.getImageUrl() != null) {
            equipment.setImageUrl(normalizeNullable(request.getImageUrl()));
        }
        if (request.getCategoryId() != null) {
            equipment.setCategory(resolveCategory(request.getCategoryId()));
        }
        if (request.getBrandId() != null) {
            equipment.setBrand(resolveBrand(request.getBrandId()));
        }

        equipmentRepository.save(equipment);
        log.info("Updated equipment [{}]: {}", id, equipment.getName());
        return toResponse(equipment);
    }

    // ─────────────────────────────────────────────────────────
    // API #15 — SOFT DELETE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public void deleteEquipment(UUID id) {
        Equipment equipment = findOrThrow(id);

        // Guard: từ chối nếu còn SKU đang borrowed hoặc reserved
        boolean hasActiveLoan = skuRepository.existsByEquipmentIdAndStatusIn(
                id, List.of(SkuStatus.BORROWED, SkuStatus.RESERVED));

        if (hasActiveLoan) {
            throw new ConflictException(
                    "Cannot delete equipment: there are SKUs currently borrowed or reserved.");
        }

        equipment.setDeletedAt(OffsetDateTime.now());
        equipmentRepository.save(equipment);
        log.info("Soft-deleted equipment [{}]: {}", id, equipment.getName());
    }

    // ─────────────────────────────────────────────────────────
    // UPLOAD ẢNH THIẾT BỊ
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public EquipmentResponse uploadEquipmentImage(UUID id, MultipartFile file) {
        Equipment equipment = findOrThrow(id);
        String oldUrl = equipment.getImageUrl();
        String newUrl = cloudinaryService.uploadFile(file, "equipments");

        registerImageReplacementCleanup(oldUrl, newUrl);
        equipment.setImageUrl(newUrl);
        equipmentRepository.save(equipment);

        log.info("Updated image for equipment [{}]: {}", id, newUrl);
        return toResponse(equipment);
    }

    @Override
    @Transactional
    public EquipmentResponse deleteEquipmentImage(UUID id) {
        Equipment equipment = findOrThrow(id);
        String oldUrl = equipment.getImageUrl();
        equipment.setImageUrl(null);
        equipmentRepository.save(equipment);
        deleteImageAfterCommit(oldUrl);
        return toResponse(equipment);
    }

    private void registerImageReplacementCleanup(String oldUrl, String newUrl) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteCloudinaryImage(oldUrl);
            }

            @Override
            public void afterCompletion(int status) {
                if (status != TransactionSynchronization.STATUS_COMMITTED) {
                    deleteCloudinaryImage(newUrl);
                }
            }
        });
    }

    private void deleteImageAfterCommit(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteCloudinaryImage(imageUrl);
            }
        });
    }

    private void deleteCloudinaryImage(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) return;
        cloudinaryService.deleteFile(cloudinaryService.extractPublicId(imageUrl));
    }

    // ─────────────────────────────────────────────────────────
    // HELPERS
    // ─────────────────────────────────────────────────────────

    /** Tìm equipment theo ID, throw 404 nếu không tồn tại hoặc đã bị soft delete */
    private Equipment findOrThrow(UUID id) {
        return equipmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found with id: " + id));
    }

    /**
     * Resolve category từ UUID — null input → trả null (category không bắt buộc)
     */
    private EquipmentCategory resolveCategory(UUID categoryId) {
        if (categoryId == null)
            return null;
        return categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Category not found with id: " + categoryId));
    }

    /** Resolve brand từ UUID — null input → trả null (brand không bắt buộc) */
    private EquipmentBrand resolveBrand(UUID brandId) {
        if (brandId == null)
            return null;
        return brandRepository.findById(brandId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Brand not found with id: " + brandId));
    }

    /** Map Equipment entity → EquipmentResponse DTO */
    private EquipmentResponse toResponse(Equipment e) {
        // lastAuditedAt: MAX(created_at) trong equipment_audits cho equipment này.
        // null nếu chưa từng kiểm kê.
        var lastAuditedAt = auditRepository
                .findLastAuditedAtByEquipmentId(e.getId())
                .orElse(null);

        return EquipmentResponse.builder()
                .id(e.getId())
                .name(e.getName())
                .description(e.getDescription())
                .imageUrl(resolveDisplayImageUrl(e))
                .category(e.getCategory() != null ? toCategoryResponse(e.getCategory()) : null)
                .brand(e.getBrand() != null ? toBrandResponse(e.getBrand()) : null)
                .managementType(e.getManagementType())
                .totalQuantity(e.getTotalQuantity())
                .availableQuantity(e.getAvailableQuantity())
                .forSaleQuantity(e.getForSaleQuantity())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .lastAuditedAt(lastAuditedAt)
                .build();
    }

    private EquipmentResponse toResponseWithAvailability(Equipment e, int remainingInWindow) {
        var lastAuditedAt = auditRepository.findLastAuditedAtByEquipmentId(e.getId()).orElse(null);
        return EquipmentResponse.builder()
                .id(e.getId())
                .name(e.getName())
                .description(e.getDescription())
                .imageUrl(resolveDisplayImageUrl(e))
                .category(e.getCategory() != null ? toCategoryResponse(e.getCategory()) : null)
                .brand(e.getBrand() != null ? toBrandResponse(e.getBrand()) : null)
                .managementType(e.getManagementType())
                .totalQuantity(e.getTotalQuantity())
                .availableQuantity(e.getAvailableQuantity())
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .lastAuditedAt(lastAuditedAt)
                .remainingInWindow(remainingInWindow)
                .build();
    }

    private CategoryResponse toCategoryResponse(EquipmentCategory c) {
        return CategoryResponse.builder()
                .id(c.getId())
                .name(c.getName())
                .description(c.getDescription())
                .imageUrl(c.getImageUrl())
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
    }

    private String resolveDisplayImageUrl(Equipment equipment) {
        String equipmentImage = normalizeNullable(equipment.getImageUrl());
        if (equipmentImage != null) {
            return equipmentImage;
        }
        return equipment.getCategory() == null
                ? null
                : normalizeNullable(equipment.getCategory().getImageUrl());
    }

    private String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private BrandResponse toBrandResponse(EquipmentBrand b) {
        return BrandResponse.builder()
                .id(b.getId())
                .name(b.getName())
                .createdAt(b.getCreatedAt())
                .updatedAt(b.getUpdatedAt())
                .build();
    }

    private EquipmentSkuResponse toSkuResponse(EquipmentSku s) {
        return EquipmentSkuResponse.builder()
                .id(s.getId())
                .skuCode(s.getSkuCode())
                .status(s.getStatus())
                .notes(s.getNotes())
                .updatedAt(s.getUpdatedAt())
                .warrantyExpiresAt(s.getWarrantyExpiresAt())
                .warrantyStartedAt(s.getWarrantyStartedAt())
                .damagedAt(s.getDamagedAt())
                .disposedAt(s.getDisposedAt())
                .batchId(s.getBatch() != null ? s.getBatch().getId() : null)
                .batchCode(s.getBatch() != null ? s.getBatch().getBatchCode() : null)
                .contractNumber(s.getBatch() != null ? s.getBatch().getContractNumber() : null)
                .build();
    }

    private ImportBatchResponse toImportBatchResponse(ImportBatch b) {
        if (b == null) return null;
        return ImportBatchResponse.builder()
                .id(b.getId())
                .batchCode(b.getBatchCode())
                .quantity(b.getQuantity())
                .usableQuantity(b.getUsableQuantity())
                .lostQuantity(b.getLostQuantity())
                .warrantyExpiresAt(b.getWarrantyExpiresAt())
                .warrantyStartedAt(b.getWarrantyStartedAt())
                .contractNumber(b.getContractNumber())
                .supplier(b.getSupplier())
                .note(b.getNote())
                .importedByName(b.getImportedBy() != null ? b.getImportedBy().getFullName() : null)
                .createdAt(b.getCreatedAt())
                .build();
    }

    // ─────────────────────────────────────────────────────────
    // API #17 — GET /equipments/stats
    // ─────────────────────────────────────────────────────────
    @Override
    public InventoryStatsResponse getStats() {
        int totalTypes = (int) equipmentRepository.countByDeletedAtIsNull();
        long totalInStock = skuRepository.sumTotalQuantity();
        long totalAvailable = skuRepository.sumAvailableQuantity();

        return InventoryStatsResponse.builder()
                .totalTypes(totalTypes)
                .totalInStock(totalInStock)
                .totalAvailable(totalAvailable)
                .totalReserved(skuRepository.countByStatus(SkuStatus.RESERVED))
                .totalBorrowed(skuRepository.countByStatus(SkuStatus.BORROWED))
                .totalMaintenance(skuRepository.countByStatus(SkuStatus.MAINTENANCE))
                .totalDamaged(skuRepository.countByStatus(SkuStatus.DAMAGED))
                .totalLost(skuRepository.countByStatus(SkuStatus.LOST))
                .build();
    }

    // ─────────────────────────────────────────────────────────
    // API #18 — POST /equipments/{id}/import
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public ImportStockResponse importStock(UUID id, ImportStockRequest request) {
        // Pessimistic lock để tránh race condition khi 2 request nhập kho đồng thời
        Equipment equipment = equipmentRepository.findByIdWithLock(id)
                .orElseThrow(() -> new ResourceNotFoundException("Equipment not found with id: " + id));

        int qty = request.getQuantity();
        equipment.setTotalQuantity(equipment.getTotalQuantity() + qty);
        equipment.setAvailableQuantity(equipment.getAvailableQuantity() + qty);
        equipmentRepository.save(equipment);

        // 1. Lấy user thực hiện
        User importedBy = null;
        UUID userId = getCurrentUserId();
        if (userId != null) {
            importedBy = userRepository.findById(userId).orElse(null);
        }

        // 2. Tạo mã lô tự sinh
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        String dateStr = today.format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
        String letters = equipment.getName().replaceAll("[^a-zA-Z]", "").toUpperCase();
        String prefix = letters.substring(0, Math.min(3, letters.length()));
        if (prefix.isEmpty()) {
            prefix = "EQP";
        }
        long seqToday = importBatchRepository.countBatchesByEquipmentAndDate(id, today) + 1;
        String batchCode = String.format("IMP-%s-%s-%03d", prefix, dateStr, seqToday);

        // warrantyStartedAt: dùng giá trị từ request hoặc mặc định = now()
        OffsetDateTime warrantyStartedAt = request.getWarrantyStartedAt() != null
                ? request.getWarrantyStartedAt()
                : OffsetDateTime.now();

        // 3. Tạo ImportBatch
        ImportBatch batch = ImportBatch.builder()
                .equipment(equipment)
                .batchCode(batchCode)
                .quantity(qty)
                .usableQuantity(qty)
                .lostQuantity(0)
                .warrantyExpiresAt(request.getWarrantyExpiresAt())
                .warrantyStartedAt(warrantyStartedAt)
                .contractNumber(request.getContractNumber())
                .supplier(request.getSupplier())
                .note(request.getNote())
                .importedBy(importedBy)
                .build();
        importBatchRepository.save(batch);

        List<EquipmentSku> createdSkus = new ArrayList<>();

        if (equipment.getManagementType() == ManagementType.BY_SERIAL) {
            // Lấy sequence lớn nhất hiện có — an toàn hơn COUNT(*) khi có hard delete
            int maxSeq = skuRepository.findMaxSequenceByEquipmentId(id);

            for (int i = 1; i <= qty; i++) {
                int sequence = maxSeq + i;
                String skuCode = generateSkuCode(equipment, sequence);

                EquipmentSku sku = EquipmentSku.builder()
                        .equipment(equipment)
                        .skuCode(skuCode)
                        .status(SkuStatus.AVAILABLE)
                        .warrantyExpiresAt(request.getWarrantyExpiresAt())
                        .warrantyStartedAt(warrantyStartedAt)
                        .batch(batch)
                        .build();
                skuRepository.save(sku);
                createdSkus.add(sku);

                skuLogService.logStatusChange(
                        sku,
                        null,
                        SkuStatus.AVAILABLE,
                        userId,
                        SkuLogSource.STOCK_IMPORT,
                        "Nhập kho lô " + batchCode);
            }
        }

        log.info("Imported {} units into equipment [{}] ({}) in batch {}",
                qty, equipment.getName(), equipment.getManagementType(), batchCode);

        return ImportStockResponse.builder()
                .equipmentId(id)
                .importedQuantity(qty)
                .createdSkus(createdSkus.stream().map(this::toSkuResponse).toList())
                .batch(toImportBatchResponse(batch))
                .build();
    }

    /**
     * Sinh mã SKU: PREFIX-SUFFIX-SEQUENCE
     * PREFIX = 3 ký tự chữ cái đầu tên equipment (viết hoa, loại bỏ ký tự không
     * phải chữ)
     * SUFFIX = 4 ký tự cuối UUID equipment (viết hoa)
     * SEQUENCE = số thứ tự 3 chữ số (001, 002, ...)
     */
    private String generateSkuCode(Equipment equipment, int sequence) {
        String letters = equipment.getName().replaceAll("[^a-zA-Z]", "").toUpperCase();
        String prefix = letters.substring(0, Math.min(3, letters.length()));
        if (prefix.isEmpty())
            prefix = "EQP";

        String uuidStr = equipment.getId().toString().replace("-", "");
        String suffix = uuidStr.substring(uuidStr.length() - 4).toUpperCase();

        return String.format("%s-%s-%03d", prefix, suffix, sequence);
    }

    // ─────────────────────────────────────────────────────────
    // API #19 — GET /equipments/{id}/items
    // ─────────────────────────────────────────────────────────
    @Override
    public List<EquipmentSkuResponse> getSkusByEquipment(
            UUID id,
            SkuStatus status,
            UUID batchId,
            OffsetDateTime warrantyFrom,
            OffsetDateTime warrantyTo
    ) {
        // Validate equipment tồn tại và chưa bị soft delete
        if (!equipmentRepository.existsById(id)) {
            throw new ResourceNotFoundException("Equipment not found with id: " + id);
        }
        // BY_QUANTITY không có SKU → trả [] (không throw lỗi, hành vi đã document)
        return skuRepository.findByEquipmentIdAndStatusAndFilters(id, status, batchId, warrantyFrom, warrantyTo)
                .stream()
                .map(this::toSkuResponse)
                .toList();
    }

    @Override
    public List<ImportBatchResponse> getImportBatches(
            UUID equipmentId,
            UUID batchId,
            OffsetDateTime warrantyFrom,
            OffsetDateTime warrantyTo
    ) {
        if (!equipmentRepository.existsById(equipmentId)) {
            throw new ResourceNotFoundException("Equipment not found with id: " + equipmentId);
        }
        return importBatchRepository.findByEquipmentIdWithFilters(equipmentId, batchId, warrantyFrom, warrantyTo)
                .stream()
                .map(this::toImportBatchResponse)
                .toList();
    }

    // ─────────────────────────────────────────────────────────
    // API #20 — PUT /equipments/items/{itemId}/status
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public EquipmentSkuResponse updateSkuStatus(UUID itemId, UpdateSkuStatusRequest request) {
        applyWarehouseSkuStatus(
                itemId,
                request.getStatus(),
                SkuLogSource.ADMIN_STATUS_UPDATE,
                getCurrentUserId(),
                request.getNotes());

        EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(itemId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU not found or equipment deleted: " + itemId));
        return toSkuResponse(sku);
    }

    @Override
    @Transactional
    public void applyWarehouseSkuStatus(
            UUID skuId,
            SkuStatus to,
            SkuLogSource source,
            UUID changedBy,
            String notes) {

        EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(skuId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU not found or equipment deleted: " + skuId));

        SkuStatus from = sku.getStatus();
        validateSkuTransition(from, to, sku.getSkuCode());

        int availableDelta = computeAvailableDelta(from, to);
        if (availableDelta != 0) {
            Equipment equipment = equipmentRepository.findByIdWithLock(sku.getEquipment().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment not found: " + sku.getEquipment().getId()));
            equipment.setAvailableQuantity(equipment.getAvailableQuantity() + availableDelta);
            equipmentRepository.save(equipment);
        }

        sku.setStatus(to);
        applySkuLifecycleTimestamps(sku, from, to);
        if (notes != null) {
            sku.setNotes(notes);
        }
        skuRepository.save(sku);

        skuLogService.logStatusChange(sku, from, to, changedBy, source, notes);
        log.info("SKU [{}]: {} → {} (source={}, available delta={})",
                sku.getSkuCode(), from, to, source, availableDelta);
    }

    @Override
    @Transactional
    public void applyQuantityRepairResult(
            UUID equipmentId,
            int quantity,
            RepairItemResult result,
            UUID changedBy,
            String notes) {

        if (quantity < 1) {
            throw new BadRequestException("Số lượng phải >= 1.");
        }

        Equipment equipment = equipmentRepository.findByIdWithLock(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy thiết bị: " + equipmentId));

        if (equipment.getManagementType() != ManagementType.BY_QUANTITY) {
            throw new BadRequestException(
                    "applyQuantityRepairResult chỉ áp dụng cho BY_QUANTITY.");
        }

        int repairablePool = computeRepairablePool(equipment);
        if (quantity > repairablePool) {
            throw new ConflictException(
                    "Không đủ đơn vị trong pool sửa chữa (cần " + quantity
                            + ", còn " + repairablePool + ").");
        }

        if (result == RepairItemResult.REPAIRED) {
            int prev = equipment.getAvailableQuantity();
            equipment.setAvailableQuantity(
                    Math.min(equipment.getTotalQuantity(), prev + quantity));
            log.info("BY_QUANTITY repair REPAIRED: equipment={}, qty={}, available {} → {} (by={})",
                    equipmentId, quantity, prev, equipment.getAvailableQuantity(), changedBy);
        } else {
            int prev = equipment.getForSaleQuantity();
            equipment.setForSaleQuantity(prev + quantity);
            if (equipment.getTotalQuantity()
                    < equipment.getAvailableQuantity() + equipment.getForSaleQuantity()) {
                throw new ConflictException(
                        "Vượt quá tồn kho sau khi chuyển sang for_sale.");
            }
            log.info("BY_QUANTITY repair UNREPAIRABLE: equipment={}, qty={}, forSale {} → {} (by={})",
                    equipmentId, quantity, prev, equipment.getForSaleQuantity(), changedBy);
        }

        equipmentRepository.save(equipment);
    }

    @Override
    @Transactional
    public void liquidateForSaleSku(UUID skuId, UUID adminId, String notes) {
        EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(skuId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU not found or equipment deleted: " + skuId));
        if (sku.getStatus() != SkuStatus.FOR_SALE) {
            throw new ConflictException(
                    "SKU " + sku.getSkuCode() + " phải ở trạng thái FOR_SALE, hiện tại: "
                            + sku.getStatus());
        }

        applyWarehouseSkuStatus(
                skuId,
                SkuStatus.DISPOSED,
                SkuLogSource.LIQUIDATION_SOLD,
                adminId,
                notes);

        Equipment equipment = equipmentRepository.findByIdWithLock(sku.getEquipment().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment not found: " + sku.getEquipment().getId()));
        reduceEquipmentTotalBy(equipment, 1, notes, adminId, null);
    }

    @Override
    @Transactional
    public void liquidateForSaleQuantity(UUID equipmentId, int quantity, UUID adminId, String notes) {
        if (quantity < 1) {
            throw new BadRequestException("Số lượng phải >= 1.");
        }

        Equipment equipment = equipmentRepository.findByIdWithLock(equipmentId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy thiết bị: " + equipmentId));
        if (equipment.getManagementType() != ManagementType.BY_QUANTITY) {
            throw new BadRequestException("liquidateForSaleQuantity chỉ áp dụng cho BY_QUANTITY.");
        }
        if (quantity > equipment.getForSaleQuantity()) {
            throw new ConflictException(
                    "Vượt quá số lượng chờ bán (cần " + quantity
                            + ", còn " + equipment.getForSaleQuantity() + ").");
        }

        equipment.setForSaleQuantity(equipment.getForSaleQuantity() - quantity);
        reduceEquipmentTotalBy(equipment, quantity, notes, adminId, null);
        log.info("BY_QUANTITY liquidation: equipment={}, qty={}, forSale={}, total={}",
                equipmentId, quantity, equipment.getForSaleQuantity(), equipment.getTotalQuantity());
    }

    /**
     * Giảm totalQuantity và ghi EquipmentAudit — dùng cho liquidation và scheduler.
     */
    void reduceEquipmentTotalBy(
            Equipment equipment,
            int count,
            String reason,
            UUID adminId,
            UUID sessionId) {
        if (count <= 0) {
            return;
        }
        int previousQty = equipment.getTotalQuantity();
        int newQty = Math.max(0, previousQty - count);
        equipment.setTotalQuantity(newQty);
        equipment.setAvailableQuantity(Math.min(equipment.getAvailableQuantity(), newQty));
        equipmentRepository.save(equipment);

        auditRepository.save(com.capstone.campus_facility_management.entity.EquipmentAudit.builder()
                .equipment(equipment)
                .previousQty(previousQty)
                .newQty(newQty)
                .reason(reason != null ? reason : "Giảm tồn kho " + count + " đơn vị")
                .createdBy(adminId)
                .sessionId(sessionId)
                .build());
    }

    /** Pool đơn vị có thể gắn phiếu sửa / ghi kết quả BY_QUANTITY. */
    public static int computeRepairablePool(Equipment equipment) {
        return Math.max(0,
                equipment.getTotalQuantity()
                        - equipment.getAvailableQuantity()
                        - equipment.getForSaleQuantity());
    }

    /**
     * Matrix transition hợp lệ (Warehouse phụ trách):
     * available → maintenance | damaged | lost
     * maintenance → available | damaged | lost | for_sale
     * damaged → available | maintenance
     * lost → available
     *
     * Từ chối (400): tất cả transition liên quan đến BORROWED hoặc RESERVED.
     */
    private void validateSkuTransition(SkuStatus from, SkuStatus to, String skuCode) {
        if (from == to) {
            throw new IllegalArgumentException(
                    "SKU " + skuCode + " đã ở trạng thái " + from);
        }

        // Từ chối nếu đách hoặc nguồn liên quan Borrow team
        if (from == SkuStatus.BORROWED || from == SkuStatus.RESERVED) {
            throw new IllegalArgumentException(
                    "SKU " + skuCode + " đang " + from + " — Admin kho không được phép thay đổi trạng thái này.");
        }
        if (to == SkuStatus.BORROWED || to == SkuStatus.RESERVED) {
            throw new IllegalArgumentException(
                    "Không thể chuyển SKU sang " + to + " trực tiếp — chỉ hệ thống mượn đồ được phép.");
        }

        // Từ chối transition không có trong matrix
        boolean valid = switch (from) {
            case AVAILABLE -> to == SkuStatus.MAINTENANCE || to == SkuStatus.DAMAGED || to == SkuStatus.LOST;
            case MAINTENANCE -> to == SkuStatus.AVAILABLE || to == SkuStatus.DAMAGED
                    || to == SkuStatus.LOST || to == SkuStatus.FOR_SALE;
            case DAMAGED -> to == SkuStatus.AVAILABLE || to == SkuStatus.MAINTENANCE;
            case LOST -> to == SkuStatus.AVAILABLE;
            case FOR_SALE -> to == SkuStatus.DISPOSED;
            default -> false;
        };

        if (!valid) {
            throw new IllegalArgumentException(
                    "Chuyển trạng thái " + from + " → " + to + " không hợp lệ.");
        }
    }

    /**
     * Tính tác động lên available_quantity:
     * +1: * → AVAILABLE (hàng trở lại khả dụng)
     * -1: AVAILABLE → * (hàng rời khỏi AVAILABLE)
     * 0: không thay đổi (ví dụ MAINTENANCE → DAMAGED)
     */
    private int computeAvailableDelta(SkuStatus from, SkuStatus to) {
        if (to == SkuStatus.AVAILABLE)
            return +1;
        if (from == SkuStatus.AVAILABLE)
            return -1;
        return 0;
    }

    private void applySkuLifecycleTimestamps(EquipmentSku sku, SkuStatus from, SkuStatus to) {
        OffsetDateTime now = OffsetDateTime.now();
        if (to == SkuStatus.DAMAGED && from != SkuStatus.DAMAGED) {
            sku.setDamagedAt(now);
            sku.setDisposedAt(null);
            return;
        }
        if (to == SkuStatus.AVAILABLE) {
            sku.setDamagedAt(null);
            sku.setDisposedAt(null);
            return;
        }
        if (to == SkuStatus.DISPOSED) {
            if (sku.getDamagedAt() == null) {
                sku.setDamagedAt(now);
            }
            sku.setDisposedAt(now);
        }
    }

    // ─────────────────────────────────────────────────────────
    // API #21 — POST /equipments/items/print-labels
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public List<EquipmentSkuResponse> printLabels(PrintLabelsRequest request) {
        return request.getSkuIds().stream()
                .map(skuId -> skuRepository.findByIdWithActiveEquipment(skuId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "SKU not found or equipment deleted: " + skuId)))
                .map(this::toSkuResponse)
                .toList();
    }

    // ─────────────────────────────────────────────────────────
    // QR Scanner — GET /equipments/items/lookup?code=
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public EquipmentSkuResponse lookupBySkuCode(String skuCode) {
        EquipmentSku sku = skuRepository.findBySkuCode(skuCode)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU not found: " + skuCode));

        // Guard: equipment cha đã bị soft delete → 404
        if (sku.getEquipment().getDeletedAt() != null) {
            throw new ResourceNotFoundException(
                    "SKU not found: " + skuCode);
        }

        return toSkuResponse(sku);
    }

    /**
     * Lấy UUID của Admin đang đăng nhập từ SecurityContext.
     */
    private UUID getCurrentUserId() {
        try {
            String email = SecurityContextHolder.getContext().getAuthentication().getName();
            return userRepository.findByEmail(email)
                    .map(User::getId)
                    .orElse(null);
        } catch (Exception e) {
            log.warn("Không thể lấy thông tin người dùng từ SecurityContext: {}", e.getMessage());
            return null;
        }
    }

    // ─────────────────────────────────────────────────────────
    // E1 — EXPORT EQUIPMENT LIST CSV
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public byte[] exportEquipmentsCsv(UUID categoryId, UUID brandId, String keyword, ManagementType managementType) {
        // Reuse spec đã có trong getAllEquipments
        Specification<Equipment> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            if (categoryId != null)     predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            if (brandId != null)        predicates.add(cb.equal(root.get("brand").get("id"), brandId));
            if (keyword != null && !keyword.isBlank())
                predicates.add(cb.like(cb.lower(root.get("name")), "%" + keyword.toLowerCase() + "%"));
            if (managementType != null) predicates.add(cb.equal(root.get("managementType"), managementType));
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };

        List<Equipment> equipments = equipmentRepository.findAll(spec);

        java.time.format.DateTimeFormatter dtf = java.time.format.DateTimeFormatter
                .ofPattern("dd/MM/yyyy HH:mm")
                .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        java.time.format.DateTimeFormatter df = java.time.format.DateTimeFormatter
                .ofPattern("dd/MM/yyyy")
                .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));

        StringBuilder sb = new StringBuilder("\uFEFF"); // BOM UTF-8 cho Excel
        sb.append("Tên thiết bị,Danh mục,Thương hiệu,Loại quản lý,")
          .append("Tổng,Sẵn sàng,Đang mượn,Bảo trì,Hư hỏng,Mất,")
          .append("Ngày nhập kho gần nhất,Ngày kiểm kê gần nhất,Ngày tạo\n");

        for (Equipment eq : equipments) {
            UUID eqId = eq.getId();
            long borrowed    = skuRepository.countSkuByEquipmentIdAndStatus(eqId, SkuStatus.BORROWED);
            long maintenance = skuRepository.countSkuByEquipmentIdAndStatus(eqId, SkuStatus.MAINTENANCE);
            long damaged     = skuRepository.countSkuByEquipmentIdAndStatus(eqId, SkuStatus.DAMAGED);
            long lost        = skuRepository.countSkuByEquipmentIdAndStatus(eqId, SkuStatus.LOST);

            java.time.OffsetDateTime lastAuditedAt = auditRepository
                    .findLastAuditedAtByEquipmentId(eqId).orElse(null);
            java.time.OffsetDateTime lastImportedAt = skuLogRepository
                    .findLatestImportDateByEquipmentId(eqId).orElse(null);

            sb.append(String.format("\"%s\",%s,%s,%s,%d,%d,%d,%d,%d,%d,%s,%s,%s\n",
                    eq.getName().replace("\"", "\"\""),
                    eq.getCategory() != null ? csvEscape(eq.getCategory().getName()) : "",
                    eq.getBrand()    != null ? csvEscape(eq.getBrand().getName())    : "",
                    eq.getManagementType(),
                    eq.getTotalQuantity(),
                    eq.getAvailableQuantity(),
                    borrowed,
                    maintenance,
                    damaged,
                    lost,
                    lastImportedAt != null ? df.format(lastImportedAt) : "—",
                    lastAuditedAt != null ? df.format(lastAuditedAt) : "—",
                    dtf.format(eq.getCreatedAt())
            ));
        }

        log.info("Exported equipment CSV: {} records", equipments.size());
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    // ─────────────────────────────────────────────────────────
    // E2 — EXPORT SKU LIST CSV
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public byte[] exportEquipmentSkusCsv(UUID equipmentId, SkuStatus status) {
        Equipment equipment = findOrThrow(equipmentId);

        List<EquipmentSku> skus = skuRepository.findByEquipmentIdAndStatus(equipmentId, status);

        java.time.format.DateTimeFormatter dtf = java.time.format.DateTimeFormatter
                .ofPattern("dd/MM/yyyy HH:mm")
                .withZone(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));

        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("Mã SKU,Trạng thái,Ghi chú,Tên thiết bị,Cập nhật lần cuối,Người cập nhật\n");

        for (EquipmentSku sku : skus) {
            String updatedByName = "";
            if (sku.getUpdatedBy() != null) {
                updatedByName = userRepository.findById(sku.getUpdatedBy())
                        .map(User::getFullName)
                        .orElse("");
            }

            sb.append(String.format("%s,%s,\"%s\",\"%s\",%s,%s\n",
                    sku.getSkuCode(),
                    sku.getStatus(),
                    sku.getNotes() != null ? sku.getNotes().replace("\"", "\"\"") : "",
                    equipment.getName().replace("\"", "\"\""),
                    dtf.format(sku.getUpdatedAt()),
                    updatedByName
            ));
        }

        log.info("Exported SKU CSV for equipment [{}]: {} records", equipment.getName(), skus.size());
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    // ─────────────────────────────────────────────────────────
    // B2 — EXPORT BY_QUANTITY BATCH LABELS XLSX
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public byte[] exportBatchLabels(UUID equipmentId, UUID batchId) {
        Equipment equipment = findOrThrow(equipmentId);
        if (equipment.getManagementType() != ManagementType.BY_QUANTITY) {
            throw new BadRequestException("Chỉ hỗ trợ xuất tem lô cho thiết bị quản lý theo số lượng.");
        }

        ImportBatch batch = importBatchRepository.findById(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Import batch not found with id: " + batchId));
        if (!batch.getEquipment().getId().equals(equipmentId)) {
            throw new BadRequestException("Lô nhập kho không thuộc thiết bị đã chọn.");
        }
        if (batch.getQuantity() <= 0) {
            throw new BadRequestException("Lô nhập kho không có số lượng hợp lệ để xuất tem.");
        }

        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Tem kiem ke");
            CreationHelper creationHelper = workbook.getCreationHelper();

            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            CellStyle dataStyle = workbook.createCellStyle();
            dataStyle.setBorderBottom(BorderStyle.THIN);
            dataStyle.setBorderTop(BorderStyle.THIN);
            dataStyle.setBorderLeft(BorderStyle.THIN);
            dataStyle.setBorderRight(BorderStyle.THIN);

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.cloneStyleFrom(dataStyle);
            dateStyle.setDataFormat(creationHelper.createDataFormat().getFormat("dd/mm/yyyy"));

            Row titleRow = sheet.createRow(0);
            Cell titleCell = titleRow.createCell(0);
            titleCell.setCellValue("Danh sách tem kiểm kê lô " + batch.getBatchCode());
            titleCell.setCellStyle(titleStyle);

            Row metaRow = sheet.createRow(1);
            metaRow.createCell(0).setCellValue("Thiết bị");
            metaRow.createCell(1).setCellValue(equipment.getName());
            metaRow.createCell(2).setCellValue("Số lượng tem");
            metaRow.createCell(3).setCellValue(batch.getQuantity());

            String[] headers = {
                    "Mã tem",
                    "Giá trị quét",
                    "Mã lô",
                    "STT trong lô",
                    "Tên thiết bị",
                    "Danh mục",
                    "Thương hiệu",
                    "Số lượng lô",
                    "Bắt đầu BH",
                    "Hạn bảo hành",
                    "Hợp đồng",
                    "Nhà cung cấp",
                    "Ghi chú"
            };

            Row headerRow = sheet.createRow(3);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }

            int sequenceWidth = Math.max(4, String.valueOf(batch.getQuantity()).length());
            for (int index = 1; index <= batch.getQuantity(); index++) {
                Row row = sheet.createRow(index + 3);
                String labelNo = String.format("%0" + sequenceWidth + "d", index);
                String labelCode = batch.getBatchCode() + "-" + labelNo;

                setCell(row, 0, labelCode, dataStyle);
                setCell(row, 1, labelCode, dataStyle);
                setCell(row, 2, batch.getBatchCode(), dataStyle);
                setCell(row, 3, labelNo, dataStyle);
                setCell(row, 4, equipment.getName(), dataStyle);
                setCell(row, 5, equipment.getCategory() != null ? equipment.getCategory().getName() : "", dataStyle);
                setCell(row, 6, equipment.getBrand() != null ? equipment.getBrand().getName() : "", dataStyle);
                setCell(row, 7, batch.getQuantity(), dataStyle);
                setDateCell(row, 8, batch.getWarrantyStartedAt(), dateStyle);
                setDateCell(row, 9, batch.getWarrantyExpiresAt(), dateStyle);
                setCell(row, 10, batch.getContractNumber(), dataStyle);
                setCell(row, 11, batch.getSupplier(), dataStyle);
                setCell(row, 12, batch.getNote(), dataStyle);
            }

            sheet.createFreezePane(0, 4);
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            log.info("Exported batch labels XLSX for batch [{}]: {} labels", batch.getBatchCode(), batch.getQuantity());
            return out.toByteArray();

        } catch (IOException e) {
            log.error("Failed to generate batch labels XLSX", e);
            throw new RuntimeException("Không thể tạo file Excel tem kiểm kê: " + e.getMessage(), e);
        }
    }

    /**
     * Escape giá trị CSV: wrap trong dấu ngoặc kép, escape ngoặc kép bên trong.
     * Dùng cho các field text có thể chứa dấu phẩy hoặc ngoặc kép.
     */
    private String csvEscape(String value) {
        if (value == null) return "";
        return value.replace("\"", "\"\"");
    }

    private void setCell(Row row, int columnIndex, String value, CellStyle style) {
        Cell cell = row.createCell(columnIndex);
        cell.setCellValue(value == null ? "" : value);
        cell.setCellStyle(style);
    }

    private void setCell(Row row, int columnIndex, int value, CellStyle style) {
        Cell cell = row.createCell(columnIndex);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private void setDateCell(Row row, int columnIndex, OffsetDateTime value, CellStyle style) {
        Cell cell = row.createCell(columnIndex);
        if (value != null) {
            cell.setCellValue(java.util.Date.from(value.toInstant()));
        }
        cell.setCellStyle(style);
    }

    // ─────────────────────────────────────────────────────────
    // W1 — PATCH /equipments/items/{itemId}/warranty
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public EquipmentSkuResponse updateSkuWarranty(UUID itemId, UpdateSkuWarrantyRequest request) {
        EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(itemId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU not found or equipment deleted: " + itemId));

        // Cập nhật ngày bắt đầu bảo hành nếu có giá trị mới
        if (request.getWarrantyStartedAt() != null) {
            sku.setWarrantyStartedAt(request.getWarrantyStartedAt());
        }

        // Cập nhật ngày hết hạn nếu có giá trị mới
        if (request.getWarrantyExpiresAt() != null) {
            sku.setWarrantyExpiresAt(request.getWarrantyExpiresAt());
        }

        // Cập nhật số hợp đồng trên lô (ImportBatch) nếu có
        if (request.getContractNumber() != null && sku.getBatch() != null) {
            ImportBatch batch = sku.getBatch();
            // chuỗi rỗng "" = xóa số hợp đồng; null = giữ nguyên
            batch.setContractNumber(request.getContractNumber().isBlank()
                    ? null : request.getContractNumber().trim());
            importBatchRepository.save(batch);
        }

        skuRepository.save(sku);
        log.info("Updated warranty info for SKU [{}]", sku.getSkuCode());
        return toSkuResponse(sku);
    }

    // ─────────────────────────────────────────────────────────
    // T1 — GET /equipments/import-template (12 cột A→L)
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public byte[] downloadImportTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Danh sách thiết bị");
            CreationHelper creationHelper = workbook.getCreationHelper();

            List<String> categoryNames = categoryRepository.findAll().stream()
                    .map(EquipmentCategory::getName)
                    .filter(name -> name != null && !name.isBlank())
                    .map(this::normalizeMasterDataName)
                    .distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
            List<String> brandNames = brandRepository.findAll().stream()
                    .map(EquipmentBrand::getName)
                    .filter(name -> name != null && !name.isBlank())
                    .map(this::normalizeMasterDataName)
                    .distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();

            createImportReferenceSheet(workbook, categoryNames, brandNames);

            // ── Style: Header cột thường (xanh đậm) ──
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            headerStyle.setBorderTop(BorderStyle.THIN);
            headerStyle.setBorderLeft(BorderStyle.THIN);
            headerStyle.setBorderRight(BorderStyle.THIN);

            // ── Style: Dữ liệu ví dụ ──
            CellStyle exampleStyle = workbook.createCellStyle();
            exampleStyle.setBorderBottom(BorderStyle.THIN);
            exampleStyle.setBorderTop(BorderStyle.THIN);
            exampleStyle.setBorderLeft(BorderStyle.THIN);
            exampleStyle.setBorderRight(BorderStyle.THIN);

            String excelDateFormat = "dd/mm/yyyy";

            // ── Style: Cột F — Ngày bắt đầu BH (date picker, turquoise) ──
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(creationHelper.createDataFormat().getFormat(excelDateFormat));
            dateStyle.setBorderBottom(BorderStyle.THIN);
            dateStyle.setBorderTop(BorderStyle.THIN);
            dateStyle.setBorderLeft(BorderStyle.THIN);
            dateStyle.setBorderRight(BorderStyle.THIN);
            dateStyle.setFillForegroundColor(IndexedColors.LIGHT_TURQUOISE.getIndex());
            dateStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            dateStyle.setAlignment(HorizontalAlignment.CENTER);

            // ── Style: Cột H — Ngày hết BH (công thức EDATE, nền xanh lá nhạt) ──
            CellStyle formulaDateStyle = workbook.createCellStyle();
            formulaDateStyle.setDataFormat(creationHelper.createDataFormat().getFormat(excelDateFormat));
            formulaDateStyle.setBorderBottom(BorderStyle.THIN);
            formulaDateStyle.setBorderTop(BorderStyle.THIN);
            formulaDateStyle.setBorderLeft(BorderStyle.THIN);
            formulaDateStyle.setBorderRight(BorderStyle.THIN);
            formulaDateStyle.setFillForegroundColor(IndexedColors.LIGHT_GREEN.getIndex());
            formulaDateStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            formulaDateStyle.setAlignment(HorizontalAlignment.CENTER);

            // ── Style: Guide row (italic, xám) ──
            CellStyle guideStyle = workbook.createCellStyle();
            Font guideFont = workbook.createFont();
            guideFont.setItalic(true);
            guideFont.setColor(IndexedColors.GREY_50_PERCENT.getIndex());
            guideStyle.setFont(guideFont);
            guideStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            guideStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            guideStyle.setBorderBottom(BorderStyle.THIN);
            guideStyle.setBorderTop(BorderStyle.THIN);
            guideStyle.setBorderLeft(BorderStyle.THIN);
            guideStyle.setBorderRight(BorderStyle.THIN);

            // ══════════════════════════════════════════════════
            // ── Header row (Row 0 = Excel row 1) ─ 12 cột A→L ──
            // ══════════════════════════════════════════════════
            String[] headers = {
                "Tên thiết bị *",           // A  — bắt buộc
                "Danh mục *",               // B  — bắt buộc
                "Thương hiệu",              // C  — nullable
                "Loại quản lý *",           // D  — bắt buộc
                "Số lượng nhập *",          // E  — bắt buộc
                "Ngày bắt đầu BH",          // F  — tuỳ chọn
                "Thời hạn bảo hành",       // G  — tuỳ chọn
                "Ngày hết BH",               // H  — tự tính, tuỳ chọn
                "Số hợp đồng",              // I  — tuỳ chọn
                "Nhà cung cấp",             // J  — nullable
                "Ghi chú lô",               // K  — nullable
                "Mô tả thiết bị"            // L  — chỉ dùng khi tạo mới
            };

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
                // Cột H hẹp hơn một chút vì có formula label
                sheet.setColumnWidth(i, (i == 6 || i == 7) ? 5500 : 6000);
            }

            // ── Hướng dẫn (Row 1 = Excel row 2) ──
            String[] guides = {
                "Tối đa 150 ký tự",                               // A
                "Phải trùng tên danh mục trong hệ thống",         // B
                "Không bắt buộc — chưa có sẽ được tạo mới",       // C
                "BY_SERIAL hoặc BY_QUANTITY",                     // D
                "Số nguyên dương (VD: 3)",                        // E
                "Nhập DD/MM/YYYY — để trống = ngày nhập kho",     // F
                "Chọn từ danh sách — để trống nếu không BH",     // G
                "Tự tính từ F+G, hiển DD/MM/YYYY (có thể gõ đè)",     // H
                "Mã hợp đồng mua bán (tuỳ chọn)",                 // I
                "Có thể để trống",                                 // J
                "Ghi chú cho lô hàng",                            // K
                "Mô tả — chỉ dùng khi tạo thiết bị mới"         // L
            };
            Row guideRow = sheet.createRow(1);
            for (int i = 0; i < guides.length; i++) {
                Cell cell = guideRow.createCell(i);
                cell.setCellValue(guides[i]);
                cell.setCellStyle(guideStyle);
            }

            // ══════════════════════════════════════════════════
            // ── Dữ liệu mẫu (Row 2 & 3 = Excel row 3 & 4) ──
            // ══════════════════════════════════════════════════
            java.time.LocalDate startEx1 = java.time.LocalDate.of(2025, 1, 15);

            // --- Dòng mẫu 1 (Row index 2 = Excel row 3) ---
            Row row2 = sheet.createRow(2);
            // A
            Cell r2A = row2.createCell(0); r2A.setCellValue("[M\u1eaaU] TV Samsung 55\""); r2A.setCellStyle(exampleStyle);
            // B
            Cell r2B = row2.createCell(1); r2B.setCellValue("TV và màn hình"); r2B.setCellStyle(exampleStyle);
            // C
            Cell r2C = row2.createCell(2); r2C.setCellValue("Samsung"); r2C.setCellStyle(exampleStyle);
            // D
            Cell r2D = row2.createCell(3); r2D.setCellValue("BY_SERIAL"); r2D.setCellStyle(exampleStyle);
            // E
            Cell r2E = row2.createCell(4); r2E.setCellValue(3); r2E.setCellStyle(exampleStyle);
            // F — Ngày bắt đầu BH (date value)
            Cell r2F = row2.createCell(5);
            r2F.setCellValue(java.util.Date.from(
                startEx1.atStartOfDay(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()));
            r2F.setCellStyle(dateStyle);
            // G — Thời hạn BH (dropdown value)
            Cell r2G = row2.createCell(6); r2G.setCellValue("1 n\u0103m"); r2G.setCellStyle(exampleStyle);
            // H — Ngày hết BH (EDATE formula — Excel row 3)
            Cell r2H = row2.createCell(7);
            r2H.setCellFormula(buildEdateFormula(3));
            r2H.setCellStyle(formulaDateStyle);
            // I — Số hợp đồng
            Cell r2I = row2.createCell(8); r2I.setCellValue("HD-2025-001"); r2I.setCellStyle(exampleStyle);
            // J — Nhà cung cấp
            Cell r2J = row2.createCell(9); r2J.setCellValue("C\u00f4ng ty ABC"); r2J.setCellStyle(exampleStyle);
            // K — Ghi chú
            Cell r2K = row2.createCell(10); r2K.setCellValue("Mua l\u00f4 1"); r2K.setCellStyle(exampleStyle);
            // L — Mô tả
            Cell r2L = row2.createCell(11); r2L.setCellValue("TV d\u00f9ng cho ph\u00f2ng h\u1ecdp"); r2L.setCellStyle(exampleStyle);
            // --- Dòng mẫu 2 (Row index 3 = Excel row 4) ---
            Row row3 = sheet.createRow(3);
            Cell r3A = row3.createCell(0); r3A.setCellValue("[M\u1eaaU] Gh\u1ebf x\u1ebfp v\u0103n ph\u00f2ng"); r3A.setCellStyle(exampleStyle);
            Cell r3B = row3.createCell(1); r3B.setCellValue("Gh\u1ebf"); r3B.setCellStyle(exampleStyle);
            Cell r3C = row3.createCell(2); r3C.setCellValue(""); r3C.setCellStyle(exampleStyle);
            Cell r3D = row3.createCell(3); r3D.setCellValue("BY_QUANTITY"); r3D.setCellStyle(exampleStyle);
            Cell r3E = row3.createCell(4); r3E.setCellValue(50); r3E.setCellStyle(exampleStyle);
            // F — để trống → BE mặc định ngày upload
            Cell r3F = row3.createCell(5); r3F.setCellStyle(dateStyle);
            // G — để trống (không bảo hành)
            Cell r3G = row3.createCell(6); r3G.setCellValue(""); r3G.setCellStyle(exampleStyle);
            // H — formula (G trống → kết quả rỗng)
            Cell r3H = row3.createCell(7);
            r3H.setCellFormula(buildEdateFormula(4));
            r3H.setCellStyle(formulaDateStyle);
            Cell r3I = row3.createCell(8);  r3I.setCellValue(""); r3I.setCellStyle(exampleStyle);
            Cell r3J = row3.createCell(9);  r3J.setCellValue(""); r3J.setCellStyle(exampleStyle);
            Cell r3K = row3.createCell(10); r3K.setCellValue("Mua l\u01b0u kho"); r3K.setCellStyle(exampleStyle);
            Cell r3L = row3.createCell(11); r3L.setCellValue(""); r3L.setCellStyle(exampleStyle);

            // ══════════════════════════════════════════════════
            // ── Blank rows 4→201: áp style + formula sẵn ──
            // ══════════════════════════════════════════════════
            for (int rowIdx = 4; rowIdx <= 201; rowIdx++) {
                Row r = sheet.getRow(rowIdx);
                if (r == null) r = sheet.createRow(rowIdx);
                // Cột F — date picker (turquoise)
                Cell cellF = r.createCell(5);
                cellF.setCellStyle(dateStyle);
                // Cột H — EDATE formula + date style (light green)
                Cell cellH = r.createCell(7);
                cellH.setCellFormula(buildEdateFormula(rowIdx + 1)); // Excel row = POI index + 1
                cellH.setCellStyle(formulaDateStyle);
            }

            // ══════════════════════════════════════════════════
            // ── Data Validations ──
            // ══════════════════════════════════════════════════
            DataValidationHelper validationHelper = sheet.getDataValidationHelper();

            // Dropdown mềm từ dữ liệu DB: file cũ vẫn có thể gõ giá trị mới,
            // backend luôn đối chiếu lại với DB tại thời điểm import.
            addReferenceListValidation(sheet, validationHelper, "DanhMucDB",
                    new CellRangeAddressList(2, 201, 1, 1),
                    "Chọn danh mục",
                    "Chọn danh mục hiện có. Nếu dùng template cũ, có thể gõ đúng tên danh mục mới đã tạo trong hệ thống.");
            addReferenceListValidation(sheet, validationHelper, "ThuongHieuDB",
                    new CellRangeAddressList(2, 201, 2, 2),
                    "Chọn hoặc nhập thương hiệu",
                    "Có thể để trống. Thương hiệu chưa có trong hệ thống sẽ được tạo khi xác nhận import.");

            // Dropdown cột D — Loại quản lý (BY_SERIAL / BY_QUANTITY)
            CellRangeAddressList managementRange = new CellRangeAddressList(2, 201, 3, 3);
            DataValidationConstraint mgmtConstraint = validationHelper
                    .createExplicitListConstraint(new String[]{"BY_SERIAL", "BY_QUANTITY"});
            DataValidation mgmtValidation = validationHelper.createValidation(mgmtConstraint, managementRange);
            mgmtValidation.setShowErrorBox(true);
            mgmtValidation.createErrorBox("Gi\u00e1 tr\u1ecb kh\u00f4ng h\u1ee3p l\u1ec7",
                    "Ch\u1ec9 \u0111\u01b0\u1ee3c ch\u1ecdn BY_SERIAL ho\u1eb7c BY_QUANTITY");
            sheet.addValidationData(mgmtValidation);

            // Date picker cột F — Ngày bắt đầu BH (đảm bảo lưu số serial, không phải text)
            // Constraint DATE: luôn hiển thị date picker khi click ô F → tránh user gõ text thay vì date
            CellRangeAddressList dateColRange = new CellRangeAddressList(2, 201, 5, 5);
            DataValidationConstraint dateConstraint = validationHelper.createDateConstraint(
                    DataValidationConstraint.OperatorType.BETWEEN,
                    "DATE(1900,1,1)", "DATE(2100,12,31)", excelDateFormat
            );
            DataValidation dateValidation = validationHelper.createValidation(dateConstraint, dateColRange);
            dateValidation.setShowErrorBox(false); // không chặn nếu để trống
            dateValidation.setShowPromptBox(true);
            dateValidation.createPromptBox("Ngày bắt đầu bảo hành",
                    "Không bắt buộc. Để trống sẽ dùng ngày nhập kho làm ngày bắt đầu bảo hành.");
            sheet.addValidationData(dateValidation);

            // Dropdown c\u1ed9t G — Th\u1eddi h\u1ea1n b\u1ea3o h\u00e0nh (7 l\u1ef1a ch\u1ecdn)
            CellRangeAddressList warrantyDurRange = new CellRangeAddressList(2, 201, 6, 6);
            DataValidationConstraint durConstraint = validationHelper
                    .createExplicitListConstraint(new String[]{
                        "1 th\u00e1ng", "3 th\u00e1ng", "6 th\u00e1ng",
                        "12 th\u00e1ng", "1 n\u0103m", "2 n\u0103m", "3 n\u0103m"
                    });
            DataValidation durValidation = validationHelper.createValidation(durConstraint, warrantyDurRange);
            durValidation.setShowErrorBox(false); // cho ph\u00e9p g\u00f5 \u0111\u00e8 ng\u00e0y c\u1ee5 th\u1ec3 \u1edf c\u1ed9t H
            sheet.addValidationData(durValidation);

            String[][] instructionRows = {
                    {"Quy ước dấu *", "Chỉ các cột có dấu * mới bắt buộc phải điền."},
                    {"Sheet dữ liệu", "Nhập dữ liệu tại sheet 'Danh sách thiết bị'. Không đổi tên sheet và không xoá dòng tiêu đề."},
                    {"Dòng bắt đầu nhập", "Nhập từ dòng 3 trở đi. Dòng 1 là tiêu đề, dòng 2 là ghi chú nhanh theo từng cột."},
                    {"Cột bắt buộc", "Tên thiết bị, Danh mục, Loại quản lý và Số lượng nhập là bắt buộc."},
                    {"Loại quản lý", "BY_SERIAL: hệ thống sinh từng mã SKU riêng cho mỗi thiết bị. BY_QUANTITY: quản lý theo số lượng tổng của lô hàng."},
                    {"Danh mục", "Danh mục phải tồn tại trong hệ thống. Dropdown lấy dữ liệu tại thời điểm tải template; template cũ vẫn được phép gõ đúng tên danh mục mới."},
                    {"Thương hiệu", "Có thể để trống. Nếu đã tồn tại, hệ thống dùng lại không phân biệt chữ hoa/thường; nếu chưa có, hệ thống tạo mới khi xác nhận import."},
                    {"Bảo hành", "Ngày bắt đầu bảo hành dùng định dạng DD/MM/YYYY và không bắt buộc; để trống sẽ lấy ngày nhập kho. Thời hạn bảo hành chọn trong danh sách. Ngày hết bảo hành được tự tính và có thể gõ đè nếu cần."},
                    {"Số hợp đồng / Nhà cung cấp", "Các cột này không bắt buộc, dùng để lưu thông tin mua sắm và bảo hành của lô nhập."},
                    {"Mô tả thiết bị", "Chỉ dùng khi tạo thiết bị mới. Nếu thiết bị đã tồn tại, mô tả hiện có sẽ được giữ nguyên."},
                    {"Kiểm tra trước khi import", "Không để dòng trống xen giữa danh sách. Kiểm tra Số lượng nhập phải là số nguyên dương."}
            };
            ExcelTemplateGuideBuilder.createGuideSheet(
                    workbook,
                    "Hướng dẫn nhập kho thiết bị",
                    instructionRows);

            // ── Freeze 2 dòng đầu (header + guide) ──
            sheet.createFreezePane(0, 2);
            workbook.setActiveSheet(0);

            workbook.write(out);
            log.info("Generated import template Excel (12 c\u1ed9t A\u2192L)");
            return out.toByteArray();

        } catch (IOException e) {
            log.error("Failed to generate import template", e);
            throw new RuntimeException("Kh\u00f4ng th\u1ec3 t\u1ea1o file Excel m\u1eabu: " + e.getMessage(), e);
        }
    }

    @Override
    @Transactional
    public BulkImportResponse importBulk(MultipartFile file, boolean preview) {
        List<ParsedEquipmentImportRow> parsedRows = excelEquipmentImportParser.parse(file);
        List<BulkImportRowResult> results = new ArrayList<>();
        Map<EquipmentMatchKey, Equipment> createdEquipment = new HashMap<>();
        Map<EquipmentMatchKey, ManagementType> previewEquipment = new HashMap<>();
        Map<String, EquipmentBrand> createdBrands = new HashMap<>();
        Map<String, EquipmentBrand> previewBrands = new HashMap<>();

        for (ParsedEquipmentImportRow row : parsedRows) {
            results.add(processBulkImportRow(
                    row, preview, createdEquipment, previewEquipment, createdBrands, previewBrands));
        }

        int failedRows = (int) results.stream()
                .filter(result -> result.getStatus() == BulkImportRowStatus.FAILED)
                .count();
        return BulkImportResponse.builder()
                .preview(preview)
                .totalRows(results.size())
                .successRows(results.size() - failedRows)
                .failedRows(failedRows)
                .rows(results)
                .build();
    }

    private BulkImportRowResult processBulkImportRow(
            ParsedEquipmentImportRow row,
            boolean preview,
            Map<EquipmentMatchKey, Equipment> createdEquipment,
            Map<EquipmentMatchKey, ManagementType> previewEquipment,
            Map<String, EquipmentBrand> createdBrands,
            Map<String, EquipmentBrand> previewBrands) {
        if (row.getValidationError() != null) {
            return bulkResult(row, BulkImportRowStatus.FAILED, row.getValidationError());
        }

        EquipmentCategory category = categoryRepository.findByNameIgnoreCase(row.getCategoryName().trim())
                .orElse(null);
        if (category == null) {
            return bulkResult(row, BulkImportRowStatus.FAILED,
                    "Danh mục không tồn tại: " + row.getCategoryName());
        }

        ImportBrandResolution brandResolution = resolveImportBrand(
                row.getBrandName(), preview, createdBrands, previewBrands);
        EquipmentBrand brand = brandResolution.brand();
        EquipmentMatchKey key = EquipmentMatchKey.of(row.getEquipmentName(), category.getId(),
                brandResolution.matchKey());

        if (previewEquipment.containsKey(key)) {
            if (previewEquipment.get(key) != row.getManagementType()) {
                return bulkResult(row, BulkImportRowStatus.FAILED,
                        "Thiết bị trùng trong file nhưng có loại quản lý khác nhau");
            }
            return bulkResult(row, BulkImportRowStatus.REUSED,
                    "Sẽ dùng lại thiết bị đã được tạo ở dòng trước trong cùng file");
        }

        Equipment cached = createdEquipment.get(key);
        if (cached != null) {
            if (cached.getManagementType() != row.getManagementType()) {
                return bulkResult(row, BulkImportRowStatus.FAILED,
                        "Thiết bị trùng trong file nhưng có loại quản lý khác nhau");
            }
            importStock(cached.getId(), toImportStockRequest(row));
            return bulkResult(row, BulkImportRowStatus.REUSED,
                    "Đã dùng lại thiết bị được tạo ở dòng trước trong cùng file");
        }

        Optional<Equipment> existing = findMatchingEquipment(row.getEquipmentName(), category.getId(),
                brand == null ? null : brand.getId());
        if (existing.isPresent()) {
            Equipment equipment = existing.get();
            if (equipment.getManagementType() != row.getManagementType()) {
                return bulkResult(row, BulkImportRowStatus.FAILED,
                        "Thiết bị đã tồn tại nhưng có loại quản lý khác với dữ liệu nhập");
            }
            if (!preview) {
                importStock(equipment.getId(), toImportStockRequest(row));
            }
            return bulkResult(row, BulkImportRowStatus.REUSED, "Đã nhập thêm vào thiết bị hiện có");
        }

        if (preview) {
            previewEquipment.put(key, row.getManagementType());
            return bulkResult(row, BulkImportRowStatus.WOULD_CREATE,
                    brandResolution.newBrand()
                            ? "Sẽ tạo thương hiệu '" + brand.getName()
                                    + "', tạo thiết bị mới và dùng ảnh của danh mục"
                            : "Sẽ tạo thiết bị mới và dùng ảnh của danh mục");
        }

        Equipment equipment = Equipment.builder()
                .name(normalizeEquipmentName(row.getEquipmentName()))
                .description(normalizeNullable(row.getDescription()))
                .imageUrl(null)
                .category(category)
                .brand(brand)
                .managementType(row.getManagementType())
                .totalQuantity(0)
                .availableQuantity(0)
                .build();
        equipmentRepository.save(equipment);
        createdEquipment.put(key, equipment);
        importStock(equipment.getId(), toImportStockRequest(row));
        return bulkResult(row, BulkImportRowStatus.CREATED,
                brandResolution.newBrand()
                        ? "Đã tạo thương hiệu '" + brand.getName()
                                + "', tạo thiết bị mới và dùng ảnh của danh mục"
                        : "Đã tạo thiết bị mới và dùng ảnh của danh mục");
    }

    private ImportBrandResolution resolveImportBrand(
            String brandName,
            boolean preview,
            Map<String, EquipmentBrand> createdBrands,
            Map<String, EquipmentBrand> previewBrands) {
        if (brandName == null || brandName.isBlank()) {
            return new ImportBrandResolution(null, null, false);
        }

        String normalizedName = normalizeMasterDataName(brandName);
        Optional<EquipmentBrand> existing = brandRepository.findByNameIgnoreCase(normalizedName);
        if (existing.isPresent()) {
            EquipmentBrand brand = existing.get();
            return new ImportBrandResolution(brand, "id:" + brand.getId(), false);
        }

        String normalizedKey = normalizedName.toLowerCase(Locale.ROOT);
        Map<String, EquipmentBrand> importCache = preview ? previewBrands : createdBrands;
        EquipmentBrand cached = importCache.get(normalizedKey);
        if (cached != null) {
            String matchKey = cached.getId() == null ? "new:" + normalizedKey : "id:" + cached.getId();
            return new ImportBrandResolution(cached, matchKey, false);
        }

        EquipmentBrand brand = EquipmentBrand.builder().name(normalizedName).build();
        if (!preview) {
            brand = brandRepository.save(brand);
        }
        importCache.put(normalizedKey, brand);
        String matchKey = brand.getId() == null ? "new:" + normalizedKey : "id:" + brand.getId();
        return new ImportBrandResolution(brand, matchKey, true);
    }

    private Optional<Equipment> findMatchingEquipment(String name, UUID categoryId, UUID brandId) {
        String normalizedName = normalizeEquipmentName(name);
        return brandId == null
                ? equipmentRepository.findFirstByNameIgnoreCaseAndCategoryIdAndBrandIsNullAndDeletedAtIsNull(
                        normalizedName, categoryId)
                : equipmentRepository.findFirstByNameIgnoreCaseAndCategoryIdAndBrandIdAndDeletedAtIsNull(
                        normalizedName, categoryId, brandId);
    }

    private ImportStockRequest toImportStockRequest(ParsedEquipmentImportRow row) {
        ImportStockRequest request = new ImportStockRequest();
        request.setQuantity(row.getQuantity());
        request.setWarrantyStartedAt(row.getWarrantyStartedAt());
        request.setWarrantyExpiresAt(row.getWarrantyExpiresAt());
        request.setContractNumber(row.getContractNumber());
        request.setSupplier(row.getSupplier());
        request.setNote(row.getNote());
        return request;
    }

    private BulkImportRowResult bulkResult(
            ParsedEquipmentImportRow row, BulkImportRowStatus status, String message) {
        return BulkImportRowResult.builder()
                .rowNumber(row.getRowNumber())
                .equipmentName(row.getEquipmentName())
                .categoryName(row.getCategoryName())
                .brandName(row.getBrandName())
                .managementType(row.getManagementType())
                .quantity(row.getQuantity())
                .status(status)
                .message(message)
                .build();
    }

    private String normalizeEquipmentName(String value) {
        return value.trim().replaceAll("\\s+", " ");
    }

    private String normalizeMasterDataName(String value) {
        return value.trim().replaceAll("\\s+", " ");
    }

    private void createImportReferenceSheet(
            XSSFWorkbook workbook, List<String> categoryNames, List<String> brandNames) {
        Sheet referenceSheet = workbook.createSheet("Dữ liệu tham chiếu");
        Row header = referenceSheet.createRow(0);
        header.createCell(0).setCellValue("Danh mục");
        header.createCell(1).setCellValue("Thương hiệu");

        int maxRows = Math.max(categoryNames.size(), brandNames.size());
        for (int index = 0; index < maxRows; index++) {
            Row row = referenceSheet.createRow(index + 1);
            if (index < categoryNames.size()) row.createCell(0).setCellValue(categoryNames.get(index));
            if (index < brandNames.size()) row.createCell(1).setCellValue(brandNames.get(index));
        }

        if (!categoryNames.isEmpty()) {
            Name categoryRange = workbook.createName();
            categoryRange.setNameName("DanhMucDB");
            categoryRange.setRefersToFormula("'Dữ liệu tham chiếu'!$A$2:$A$" + (categoryNames.size() + 1));
        }
        if (!brandNames.isEmpty()) {
            Name brandRange = workbook.createName();
            brandRange.setNameName("ThuongHieuDB");
            brandRange.setRefersToFormula("'Dữ liệu tham chiếu'!$B$2:$B$" + (brandNames.size() + 1));
        }
        workbook.setSheetHidden(workbook.getSheetIndex(referenceSheet), true);
    }

    private void addReferenceListValidation(
            Sheet sheet,
            DataValidationHelper helper,
            String rangeName,
            CellRangeAddressList target,
            String promptTitle,
            String promptText) {
        if (sheet.getWorkbook().getName(rangeName) == null) return;
        DataValidationConstraint constraint = helper.createFormulaListConstraint(rangeName);
        DataValidation validation = helper.createValidation(constraint, target);
        validation.setShowErrorBox(false);
        validation.setShowPromptBox(true);
        validation.createPromptBox(promptTitle, promptText);
        sheet.addValidationData(validation);
    }

    private record ImportBrandResolution(EquipmentBrand brand, String matchKey, boolean newBrand) {}

    private record EquipmentMatchKey(String name, UUID categoryId, String brandKey) {
        private static EquipmentMatchKey of(String name, UUID categoryId, String brandKey) {
            String normalizedName = name.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
            return new EquipmentMatchKey(normalizedName, categoryId, brandKey);
        }
    }

    /**
     * Xây dựng công thức EDATE cho cột H dựa trên số hàng Excel (1-based).
     * <p>
     * Logic:
     * - Nếu G hoặc F trống → trả ""
     * - Nếu G = "1 tháng"  → EDATE(F, 1)
     * - Nếu G = "3 tháng"  → EDATE(F, 3)
     * - Nếu G = "6 tháng"  → EDATE(F, 6)
     * - Nếu G = "12 tháng" → EDATE(F, 12)
     * - Nếu G = "1 năm"    → EDATE(F, 12)
     * - Nếu G = "2 năm"    → EDATE(F, 24)
     * - Nếu G = "3 năm"    → EDATE(F, 36)
     * - Còn lại → ""
     * <p>
     * BE đọc trực tiếp giá trị date từ cột H — hoạt động đúng cả khi Admin gõ đè.
     *
     * @param excelRow số hàng Excel (1-based) — VD: row 3 → tham chiếu G3, F3
     */
    private String buildEdateFormula(int excelRow) {
        // Nếu F là date serial thì dùng trực tiếp; nếu user gõ text dd/mm/yyyy thì parse theo ngày/tháng/năm.
        String warrantyStartDate = String.format(
                "IF(ISNUMBER(F%1$d),F%1$d,DATE(VALUE(RIGHT(F%1$d,4)),VALUE(MID(F%1$d,FIND(\"/\",F%1$d)+1,FIND(\"/\",F%1$d,FIND(\"/\",F%1$d)+1)-FIND(\"/\",F%1$d)-1)),VALUE(LEFT(F%1$d,FIND(\"/\",F%1$d)-1))))",
                excelRow
        );
        return String.format(
            "IFERROR(IF(OR(ISBLANK(G%1$d),ISBLANK(F%1$d)),\"\"," +
            "IF(G%1$d=\"1 th\u00e1ng\",EDATE(%2$s,1)," +
            "IF(G%1$d=\"3 th\u00e1ng\",EDATE(%2$s,3)," +
            "IF(G%1$d=\"6 th\u00e1ng\",EDATE(%2$s,6)," +
            "IF(G%1$d=\"12 th\u00e1ng\",EDATE(%2$s,12)," +
            "IF(G%1$d=\"1 n\u0103m\",EDATE(%2$s,12)," +
            "IF(G%1$d=\"2 n\u0103m\",EDATE(%2$s,24)," +
            "IF(G%1$d=\"3 n\u0103m\",EDATE(%2$s,36),\"\")))))))),\"\")",
            excelRow,
            warrantyStartDate
        );
    }
}

