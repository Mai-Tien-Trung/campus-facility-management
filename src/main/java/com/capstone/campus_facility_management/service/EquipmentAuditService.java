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
     * API #24 — Tạo phiếu điều chỉnh số lượng (kiểm kê đột xuất).
     * Logic phức tạp theo managementType và delta.
     * createdBy lấy từ SecurityContext, không nhận từ request.
     * sessionId = null — không liên kết với phiếu kiểm kê định kỳ.
     */
    AuditResponse createAudit(CreateAuditRequest request);

    /**
     * Overload của {@link #createAudit(CreateAuditRequest)} — dùng bởi AuditSessionService
     * khi hoàn thành phiếu kiểm kê định kỳ (POST /audit-sessions/{id}/complete).
     *
     * <p>Toàn bộ logic giống hệt method cũ, chỉ khác ở chỗ set {@code sessionId}
     * vào bản ghi {@code equipment_audits} để truy vết phiếu kiểm kê.</p>
     *
     * @param sessionId UUID của AuditSession — null nếu gọi từ kiểm kê đột xuất
     */
    AuditResponse createAudit(CreateAuditRequest request, UUID sessionId);
}

