package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateBrandRequest;
import com.capstone.campus_facility_management.dto.request.UpdateBrandRequest;
import com.capstone.campus_facility_management.dto.response.BrandResponse;

import java.util.List;
import java.util.UUID;

public interface EquipmentBrandService {

    List<BrandResponse> getAllBrands();

    BrandResponse getBrandById(UUID id);

    BrandResponse createBrand(CreateBrandRequest request);

    BrandResponse updateBrand(UUID id, UpdateBrandRequest request);

    void deleteBrand(UUID id);
}
