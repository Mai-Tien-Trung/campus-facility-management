package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.request.CreateBrandRequest;
import com.capstone.campus_facility_management.dto.request.UpdateBrandRequest;
import com.capstone.campus_facility_management.dto.response.BrandResponse;
import com.capstone.campus_facility_management.entity.EquipmentBrand;
import com.capstone.campus_facility_management.exception.ConflictException;
import com.capstone.campus_facility_management.exception.ResourceNotFoundException;
import com.capstone.campus_facility_management.repository.EquipmentBrandRepository;
import com.capstone.campus_facility_management.service.EquipmentBrandService;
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
public class EquipmentBrandServiceImpl implements EquipmentBrandService {

    private final EquipmentBrandRepository brandRepository;

    // ─────────────────────────────────────────────────────────
    // GET ALL
    // ─────────────────────────────────────────────────────────
    @Override
    public List<BrandResponse> getAllBrands() {
        return brandRepository.findAll(Sort.by(Sort.Direction.ASC, "name")).stream()
                .map(this::toResponse)
                .toList();
    }

    // ─────────────────────────────────────────────────────────
    // GET BY ID
    // ─────────────────────────────────────────────────────────
    @Override
    public BrandResponse getBrandById(UUID id) {
        return toResponse(findOrThrow(id));
    }

    // ─────────────────────────────────────────────────────────
    // CREATE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public BrandResponse createBrand(CreateBrandRequest request) {
        String name = request.getName().trim();

        if (brandRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Brand name '" + name + "' already exists.");
        }

        EquipmentBrand brand = EquipmentBrand.builder()
                .name(name)
                .build();

        brandRepository.save(brand);
        log.info("Created equipment brand: {}", name);
        return toResponse(brand);
    }

    // ─────────────────────────────────────────────────────────
    // UPDATE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public BrandResponse updateBrand(UUID id, UpdateBrandRequest request) {
        EquipmentBrand brand = findOrThrow(id);

        // null = giữ nguyên giá trị cũ (PUT hoạt động như partial update)
        if (request.getName() != null) {
            String name = request.getName().trim();
            if (brandRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
                throw new ConflictException("Brand name '" + name + "' already exists.");
            }
            brand.setName(name);
        }

        brandRepository.save(brand);
        log.info("Updated equipment brand [{}]: {}", id, brand.getName());
        return toResponse(brand);
    }

    // ─────────────────────────────────────────────────────────
    // DELETE
    // ─────────────────────────────────────────────────────────
    @Override
    @Transactional
    public void deleteBrand(UUID id) {
        findOrThrow(id);

        if (brandRepository.existsActiveEquipmentByBrandId(id)) {
            throw new ConflictException(
                    "Cannot delete brand: there are equipment items still using this brand.");
        }

        brandRepository.deleteById(id);
        log.info("Deleted equipment brand [{}]", id);
    }

    // ─────────────────────────────────────────────────────────
    // HELPER
    // ─────────────────────────────────────────────────────────
    private EquipmentBrand findOrThrow(UUID id) {
        return brandRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Equipment brand not found with id: " + id));
    }

    private BrandResponse toResponse(EquipmentBrand brand) {
        return BrandResponse.builder()
                .id(brand.getId())
                .name(brand.getName())
                .createdAt(brand.getCreatedAt())
                .updatedAt(brand.getUpdatedAt())
                .build();
    }
}
