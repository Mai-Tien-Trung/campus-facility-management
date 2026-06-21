package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.request.CreateCategoryRequest;
import com.capstone.campus_facility_management.dto.request.UpdateCategoryRequest;
import com.capstone.campus_facility_management.dto.response.CategoryResponse;
import com.capstone.campus_facility_management.entity.EquipmentCategory;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentCategoryRepository;
import com.capstone.campus_facility_management.service.EquipmentCategoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class EquipmentCategoryServiceImpl implements EquipmentCategoryService {

    private final EquipmentCategoryRepository categoryRepository;

    // ─────────────────────────────────────────────────────────
    // GET ALL
    // ─────────────────────────────────────────────────────────
    @Override
    public List<CategoryResponse> getAllCategories() {
        return categoryRepository.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
                .map(this::toResponse)
                .toList();
    }

    // ─────────────────────────────────────────────────────────
    // GET BY ID
    // ─────────────────────────────────────────────────────────
    @Override
    public CategoryResponse getCategoryById(UUID id) {
        return toResponse(findOrThrow(id));
    }

    // ─────────────────────────────────────────────────────────
    // CREATE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public CategoryResponse createCategory(CreateCategoryRequest request) {
        String name = request.getName().trim();

        if (categoryRepository.existsByName(name)) {
            throw new ConflictException("Category name '" + name + "' already exists.");
        }

        EquipmentCategory category = EquipmentCategory.builder()
                .name(name)
                .description(request.getDescription())
                .imageUrl(normalizeNullable(request.getImageUrl()))
                .build();

        categoryRepository.save(category);
        log.info("Created equipment category: {}", name);
        return toResponse(category);
    }

    // ─────────────────────────────────────────────────────────
    // UPDATE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public CategoryResponse updateCategory(UUID id, UpdateCategoryRequest request) {
        EquipmentCategory category = findOrThrow(id);

        // null = giữ nguyên giá trị cũ (PUT hoạt động như partial update)
        if (request.getName() != null) {
            String name = request.getName().trim();
            if (categoryRepository.existsByNameAndIdNot(name, id)) {
                throw new ConflictException("Category name '" + name + "' already exists.");
            }
            category.setName(name);
        }
        if (request.getDescription() != null) {
            category.setDescription(request.getDescription());
        }
        if (request.getImageUrl() != null) {
            category.setImageUrl(normalizeNullable(request.getImageUrl()));
        }

        categoryRepository.save(category);
        log.info("Updated equipment category [{}]: {}", id, category.getName());
        return toResponse(category);
    }

    // ─────────────────────────────────────────────────────────
    // DELETE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public void deleteCategory(UUID id) {
        findOrThrow(id);

        if (categoryRepository.existsActiveEquipmentByCategoryId(id)) {
            throw new ConflictException(
                    "Cannot delete category: there are equipment items still using this category.");
        }

        categoryRepository.deleteById(id);
        log.info("Deleted equipment category [{}]", id);
    }

    // ─────────────────────────────────────────────────────────
    // HELPER
    // ─────────────────────────────────────────────────────────
    private EquipmentCategory findOrThrow(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment category not found with id: " + id));
    }

    private CategoryResponse toResponse(EquipmentCategory category) {
        return CategoryResponse.builder()
                .id(category.getId())
                .name(category.getName())
                .description(category.getDescription())
                .imageUrl(category.getImageUrl())
                .createdAt(category.getCreatedAt())
                .updatedAt(category.getUpdatedAt())
                .build();
    }

    private String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
