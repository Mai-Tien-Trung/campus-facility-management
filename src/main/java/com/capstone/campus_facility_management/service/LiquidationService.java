package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.response.sale.LiquidationRecordResponse;
import com.capstone.campus_facility_management.dto.response.sale.PendingQuantityLiquidationResponse;
import com.capstone.campus_facility_management.dto.response.sale.PendingSerialLiquidationResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.OffsetDateTime;

public interface LiquidationService {

    Page<PendingSerialLiquidationResponse> getPendingSerial(String keyword, Pageable pageable);

    Page<PendingQuantityLiquidationResponse> getPendingQuantity(String keyword, Pageable pageable);

    Page<LiquidationRecordResponse> getRecords(
            String keyword, OffsetDateTime from, OffsetDateTime to, Pageable pageable);
}
