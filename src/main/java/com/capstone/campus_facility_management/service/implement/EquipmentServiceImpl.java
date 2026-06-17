package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.common.enums.ManagementType;
import com.capstone.campus_facility_management.common.enums.SkuStatus;
import com.capstone.campus_facility_management.dto.request.CreateEquipmentRequest;
import com.capstone.campus_facility_management.dto.request.ImportStockRequest;
import com.capstone.campus_facility_management.dto.request.PrintLabelsRequest;
import com.capstone.campus_facility_management.dto.request.UpdateEquipmentRequest;
import com.capstone.campus_facility_management.dto.request.UpdateSkuStatusRequest;
import com.capstone.campus_facility_management.dto.request.UpdateSkuWarrantyRequest;
import com.capstone.campus_facility_management.dto.response.BrandResponse;
import com.capstone.campus_facility_management.dto.response.CategoryResponse;
import com.capstone.campus_facility_management.dto.response.EquipmentResponse;
import com.capstone.campus_facility_management.dto.response.EquipmentSkuResponse;
import com.capstone.campus_facility_management.dto.response.ImportStockResponse;
import com.capstone.campus_facility_management.dto.response.InventoryStatsResponse;
import com.capstone.campus_facility_management.entity.EquipmentSku;
import com.capstone.campus_facility_management.entity.Equipment;
import com.capstone.campus_facility_management.entity.EquipmentBrand;
import com.capstone.campus_facility_management.entity.EquipmentCategory;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.utils.BorrowTimeWindowUtil;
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
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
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
            int remaining = Math.max(0, equipment.getTotalQuantity() - overlapping);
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
                .imageUrl(request.getImageUrl())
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
            equipment.setImageUrl(request.getImageUrl());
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

        // Xoá ảnh cũ khỏi Cloudinary nếu có
        String oldUrl = equipment.getImageUrl();
        if (oldUrl != null && !oldUrl.isBlank()) {
            String oldPublicId = cloudinaryService.extractPublicId(oldUrl);
            cloudinaryService.deleteFile(oldPublicId);
        }

        // Upload ảnh mới vào folder "equipments"
        String newUrl = cloudinaryService.uploadFile(file, "equipments");
        equipment.setImageUrl(newUrl);
        equipmentRepository.save(equipment);

        log.info("Updated image for equipment [{}]: {}", id, newUrl);
        return toResponse(equipment);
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
                .imageUrl(e.getImageUrl())
                .category(e.getCategory() != null ? toCategoryResponse(e.getCategory()) : null)
                .brand(e.getBrand() != null ? toBrandResponse(e.getBrand()) : null)
                .managementType(e.getManagementType())
                .totalQuantity(e.getTotalQuantity())
                .availableQuantity(e.getAvailableQuantity())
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
                .imageUrl(e.getImageUrl())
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
                .createdAt(c.getCreatedAt())
                .updatedAt(c.getUpdatedAt())
                .build();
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
                .warrantyDocUrl(s.getWarrantyDocUrl())
                .batchId(s.getBatch() != null ? s.getBatch().getId() : null)
                .batchCode(s.getBatch() != null ? s.getBatch().getBatchCode() : null)
                .build();
    }

    private ImportBatchResponse toImportBatchResponse(ImportBatch b) {
        if (b == null) return null;
        return ImportBatchResponse.builder()
                .id(b.getId())
                .batchCode(b.getBatchCode())
                .quantity(b.getQuantity())
                .warrantyExpiresAt(b.getWarrantyExpiresAt())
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
        int totalTypes = (int) equipmentRepository.count();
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

        // 3. Tạo ImportBatch
        ImportBatch batch = ImportBatch.builder()
                .equipment(equipment)
                .batchCode(batchCode)
                .quantity(qty)
                .warrantyExpiresAt(request.getWarrantyExpiresAt())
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
        EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(itemId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU not found or equipment deleted: " + itemId));

        SkuStatus from = sku.getStatus();
        SkuStatus to = request.getStatus();

        // Validate matrix: từ chối nếu đang BORROWED hoặc RESERVED
        validateSkuTransition(from, to, sku.getSkuCode());

        // Tính tác động lên available_quantity của equipment cha
        int availableDelta = computeAvailableDelta(from, to);
        if (availableDelta != 0) {
            Equipment equipment = equipmentRepository.findByIdWithLock(sku.getEquipment().getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Equipment not found: " + sku.getEquipment().getId()));
            equipment.setAvailableQuantity(equipment.getAvailableQuantity() + availableDelta);
            equipmentRepository.save(equipment);
        }

        // Cập nhật trạng thái SKU
        sku.setStatus(to);
        if (request.getNotes() != null)
            sku.setNotes(request.getNotes());
        skuRepository.save(sku);

        skuLogService.logStatusChange(
                sku,
                from,
                to,
                getCurrentUserId(),
                SkuLogSource.ADMIN_STATUS_UPDATE,
                request.getNotes());

        log.info("SKU [{}]: {} → {} (available delta={})", sku.getSkuCode(), from, to, availableDelta);
        return toSkuResponse(sku);
    }

    /**
     * Matrix transition hợp lệ (Warehouse phụ trách):
     * available → maintenance | damaged | lost
     * maintenance → available | damaged | lost
     * damaged → available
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
            case MAINTENANCE -> to == SkuStatus.AVAILABLE || to == SkuStatus.DAMAGED || to == SkuStatus.LOST;
            case DAMAGED -> to == SkuStatus.AVAILABLE;
            case LOST -> to == SkuStatus.AVAILABLE;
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

    /**
     * Escape giá trị CSV: wrap trong dấu ngoặc kép, escape ngoặc kép bên trong.
     * Dùng cho các field text có thể chứa dấu phẩy hoặc ngoặc kép.
     */
    private String csvEscape(String value) {
        if (value == null) return "";
        return value.replace("\"", "\"\"");
    }

    // ─────────────────────────────────────────────────────────
    // W1 — PATCH /equipments/items/{itemId}/warranty
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public EquipmentSkuResponse updateSkuWarranty(UUID itemId, UpdateSkuWarrantyRequest request, MultipartFile file) {
        EquipmentSku sku = skuRepository.findByIdWithActiveEquipment(itemId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SKU not found or equipment deleted: " + itemId));

        // Priority 1: xóa PDF nếu request.isDeletePdf() = true
        if (request.isDeletePdf()) {
            String oldUrl = sku.getWarrantyDocUrl();
            if (oldUrl != null && !oldUrl.isBlank()) {
                String path = supabaseStorageService.extractPathFromUrl(oldUrl, warrantyBucket);
                supabaseStorageService.deleteFile(warrantyBucket, path);
            }
            sku.setWarrantyDocUrl(null);
            log.info("Deleted warranty PDF for SKU [{}]", sku.getSkuCode());

        } else if (file != null && !file.isEmpty()) {
            // Priority 2: upload PDF mới — validate + xóa cũ + upload mới
            // (validate được thực hiện bên trong SupabaseStorageServiceImpl.uploadFile)
            String oldUrl = sku.getWarrantyDocUrl();
            if (oldUrl != null && !oldUrl.isBlank()) {
                String oldPath = supabaseStorageService.extractPathFromUrl(oldUrl, warrantyBucket);
                supabaseStorageService.deleteFile(warrantyBucket, oldPath);
            }
            String newUrl = supabaseStorageService.uploadFile(file, warrantyBucket, "equipment-skus");
            sku.setWarrantyDocUrl(newUrl);
            log.info("Uploaded warranty PDF for SKU [{}]: {}", sku.getSkuCode(), newUrl);
        }

        // Cập nhật ngày hết hạn nếu có giá trị mới
        if (request.getWarrantyExpiresAt() != null) {
            sku.setWarrantyExpiresAt(request.getWarrantyExpiresAt());
        }

        skuRepository.save(sku);
        log.info("Updated warranty info for SKU [{}]", sku.getSkuCode());
        return toSkuResponse(sku);
    }

    // ─────────────────────────────────────────────────────────
    // T1 — GET /equipments/import-template
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)
    public byte[] downloadImportTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet("Danh sach thiet bi");

            // ── Style: Header ──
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

            // ── Style: Example rows ──
            CellStyle exampleStyle = workbook.createCellStyle();
            exampleStyle.setBorderBottom(BorderStyle.THIN);
            exampleStyle.setBorderTop(BorderStyle.THIN);
            exampleStyle.setBorderLeft(BorderStyle.THIN);
            exampleStyle.setBorderRight(BorderStyle.THIN);

            // ── Style: Date cell ── (hiển thị dạng DD/MM/YYYY, kích hoạt date picker trong Excel)
            CellStyle dateStyle = workbook.createCellStyle();
            CreationHelper creationHelper = workbook.getCreationHelper();
            dateStyle.setDataFormat(creationHelper.createDataFormat().getFormat("DD/MM/YYYY"));
            dateStyle.setBorderBottom(BorderStyle.THIN);
            dateStyle.setBorderTop(BorderStyle.THIN);
            dateStyle.setBorderLeft(BorderStyle.THIN);
            dateStyle.setBorderRight(BorderStyle.THIN);
            dateStyle.setFillForegroundColor(IndexedColors.LIGHT_TURQUOISE.getIndex());
            dateStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            dateStyle.setAlignment(HorizontalAlignment.CENTER);

            // ── Style: Required mark ──
            CellStyle requiredStyle = workbook.createCellStyle();
            Font requiredFont = workbook.createFont();
            requiredFont.setColor(IndexedColors.RED.getIndex());
            requiredFont.setBold(true);
            requiredStyle.setFont(requiredFont);
            requiredStyle.setFillForegroundColor(IndexedColors.LIGHT_YELLOW.getIndex());
            requiredStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            requiredStyle.setBorderBottom(BorderStyle.THIN);
            requiredStyle.setBorderTop(BorderStyle.THIN);
            requiredStyle.setBorderLeft(BorderStyle.THIN);
            requiredStyle.setBorderRight(BorderStyle.THIN);

            // ── Header row (Row 0) ──
            String[] headers = {
                "Tên thiết bị (*)",
                "Danh mục (*)",
                "Thương hiệu",
                "Loại quản lý (*)",
                "Số lượng nhập (*)",
                "Ngày hết bảo hành (*)",
                "Nhà cung cấp",
                "Ghi chú",
                "Mô tả thiết bị"
            };
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 6000);
            }

            // ── Hướng dẫn (Row 1) ──
            String[] guides = {
                "Tối đa 150 ký tự",
                "Phải trùng tên danh mục trong hệ thống",
                "Có thể để trống",
                "BY_SERIAL hoặc BY_QUANTITY",
                "Số nguyên dương (VD: 3)",
                "DD/MM/YYYY (VD: 31/12/2027)",
                "Có thể để trống",
                "Có thể để trống",
                "Có thể để trống"
            };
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
            Row guideRow = sheet.createRow(1);
            for (int i = 0; i < guides.length; i++) {
                Cell cell = guideRow.createCell(i);
                cell.setCellValue(guides[i]);
                cell.setCellStyle(guideStyle);
            }

            // ── Dữ liệu mẫu (Row 2 & 3) ──
            // Cột F (index 5) — ngày bảo hành — dùng Date cell thật (không phải string)
            java.time.LocalDate warrantyEx1 = java.time.LocalDate.of(2027, 12, 31);
            java.time.LocalDate warrantyEx2 = java.time.LocalDate.of(2026, 12, 31);

            Object[][] examples = {
                { "TV Samsung 55\"",       "Màn hình", "Samsung", "BY_SERIAL",   3, warrantyEx1, "Công ty ABC", "Mua lô 1",   "TV phòng họp" },
                { "Ghế xếp văn phòng", "Bàn ghế", "",        "BY_QUANTITY", 50, warrantyEx2, "",            "Mua lưu",    "" }
            };
            for (int r = 0; r < examples.length; r++) {
                Row row = sheet.createRow(r + 2);
                for (int c = 0; c < examples[r].length; c++) {
                    Cell cell = row.createCell(c);
                    Object val = examples[r][c];
                    if (val instanceof Integer) {
                        cell.setCellValue((Integer) val);
                        cell.setCellStyle(exampleStyle);
                    } else if (val instanceof java.time.LocalDate ld) {
                        // Ghi giá trị ngày thật — Excel sẽ hiển thị dạng DD/MM/YYYY và có date picker
                        cell.setCellValue(java.util.Date.from(
                            ld.atStartOfDay(java.time.ZoneId.of("Asia/Ho_Chi_Minh")).toInstant()));
                        cell.setCellStyle(dateStyle);
                    } else {
                        cell.setCellValue(val.toString());
                        cell.setCellStyle(exampleStyle);
                    }
                }
            }

            // ── Dropdown validation cho cột Loại quản lý (cột D = index 3) ──
            DataValidationHelper validationHelper = sheet.getDataValidationHelper();

            CellRangeAddressList managementTypeRange = new CellRangeAddressList(2, 1000, 3, 3);
            DataValidationConstraint managementTypeConstraint = validationHelper
                    .createExplicitListConstraint(new String[]{"BY_SERIAL", "BY_QUANTITY"});
            DataValidation managementTypeValidation = validationHelper
                    .createValidation(managementTypeConstraint, managementTypeRange);
            managementTypeValidation.setShowErrorBox(true);
            managementTypeValidation.createErrorBox("Giá trị không hợp lệ", "Chỉ được chọn BY_SERIAL hoặc BY_QUANTITY");
            // setShowDropDown không có trên interface DataValidation — dropdown arrow hiển thị mặc định
            sheet.addValidationData(managementTypeValidation);

            // ── Date format cho toàn bộ cột Ngày bảo hành (cột F = index 5) từ row 2 trở đi ──
            // Áp dateStyle cho các ô trống trong cột F để khi Admin click vào sẽ có date picker
            for (int blankRow = 4; blankRow <= 201; blankRow++) {
                Row r = sheet.getRow(blankRow);
                if (r == null) r = sheet.createRow(blankRow);
                Cell dateCell = r.createCell(5);
                dateCell.setCellStyle(dateStyle);
            }

            // ── Freeze header row ──
            sheet.createFreezePane(0, 2);

            workbook.write(out);
            log.info("Generated import template Excel");
            return out.toByteArray();

        } catch (IOException e) {
            log.error("Failed to generate import template", e);
            throw new RuntimeException("Không thể tạo file Excel mẫu: " + e.getMessage(), e);
        }
    }
}
