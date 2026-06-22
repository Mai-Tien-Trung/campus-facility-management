package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.WarrantyViewMode;
import com.capstone.campus_facility_management.dto.request.WarrantyFilter;
import com.capstone.campus_facility_management.dto.response.WarrantySummaryResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class WarrantyServiceIntegrationTest {

    @Autowired
    private WarrantyService warrantyService;

    @Test
    void summaryCombinesSerialItemsAndQuantityStock() {
        WarrantySummaryResponse summary = warrantyService.getSummary(30);

        assertNotNull(summary);
        assertEquals(
                summary.getActive() + summary.getExpiringSoon()
                        + summary.getExpired() + summary.getUnconfigured(),
                summary.getTotal());
    }

    @Test
    void supportsBatchAndSkuViews() {
        var pageable = PageRequest.of(0, 5, Sort.by("warrantyExpiresAt").ascending());

        var batchPage = warrantyService.getWarranties(filter(WarrantyViewMode.BATCH), pageable);
        var skuPage = warrantyService.getWarranties(filter(WarrantyViewMode.SKU), pageable);

        assertNotNull(batchPage);
        assertNotNull(skuPage);
        batchPage.forEach(item -> assertEquals(WarrantyViewMode.BATCH, item.getViewMode()));
        skuPage.forEach(item -> assertEquals(WarrantyViewMode.SKU, item.getViewMode()));
    }

    @Test
    void exportsFilteredWarrantyRowsWithUtf8Bom() {
        byte[] csv = warrantyService.exportWarranties(filter(WarrantyViewMode.BATCH));

        assertTrue(csv.length >= 3);
        assertEquals((byte) 0xEF, csv[0]);
        assertEquals((byte) 0xBB, csv[1]);
        assertEquals((byte) 0xBF, csv[2]);
    }

    private WarrantyFilter filter(WarrantyViewMode viewMode) {
        return WarrantyFilter.builder()
                .viewMode(viewMode)
                .expiringWithinDays(30)
                .build();
    }
}
