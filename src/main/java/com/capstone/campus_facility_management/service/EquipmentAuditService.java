package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.CreateAuditRequest;
import com.capstone.campus_facility_management.dto.response.AuditResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

public interface EquipmentAuditService {

    /**
     * API #22 — Toàn bộ lịch sử phiếu kiểm kê, phân trang, mới nhất lên trước.
     */
    Page<AuditResponse> getAllAudits(Pageable pageable);

    /**
     * API #23 — Lịch sử kiểm kê của 1 thiết bị cụ thể.
     */
    List<AuditResponse> getAuditsByEquipment(UUID equipmentId);

    /**
     * API #24 — Tạo phiếu điều chỉnh số lượng.
     * Logic phức tạp theo managementType và delta.
     * createdBy lấy từ SecurityContext, không nhận từ request.
     */
    AuditResponse createAudit(CreateAuditRequest request);
}
