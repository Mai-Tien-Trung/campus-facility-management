package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowerIncidentType;
import com.capstone.campus_facility_management.dto.response.incident.BorrowerIncidentResponse;
import com.capstone.campus_facility_management.dto.response.incident.BorrowerIncidentSummaryResponse;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.entity.BorrowRequestDetail;
import com.capstone.campus_facility_management.entity.BorrowDetailSku;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

/**
 * Dịch vụ ghi nhận và truy vấn lịch sử sự cố của người mượn.
 *
 * <p>Các sự cố được tạo tự động từ các luồng nghiệp vụ hiện tại.
 * Không cần tạo thủ công qua API.</p>
 */
public interface BorrowerIncidentService {

    // ─── Ghi nhận sự cố ─────────────────────────────────────────────────────

    /**
     * Ghi nhận sự cố NOT_COLLECTED cho một đơn mượn.
     * Chỉ tạo nếu chưa tồn tại (idempotent).
     *
     * @param borrowRequest đơn mượn bị NOT_COLLECTED
     * @param createdBy     UUID admin kích hoạt (null nếu scheduler tự động)
     */
    void recordNotCollected(BorrowRequest borrowRequest, UUID createdBy);

    /**
     * Ghi nhận sự cố OVERDUE cho một đơn mượn.
     * Chỉ tạo nếu chưa tồn tại (idempotent).
     *
     * @param borrowRequest đơn mượn được đánh dấu OVERDUE
     */
    void recordOverdue(BorrowRequest borrowRequest);

    /**
     * Ghi nhận sự cố DAMAGED cho một SKU cụ thể (BY_SERIAL).
     * Chỉ tạo nếu chưa tồn tại (idempotent theo detail + SKU + type).
     *
     * @param borrowRequest đơn mượn
     * @param detail        dòng thiết bị
     * @param detailSku     BorrowDetailSku có returnCondition = DAMAGED
     * @param createdBy     UUID người xác nhận (admin hoặc borrower B), null nếu hệ thống
     */
    void recordDamagedFromSerial(BorrowRequest borrowRequest, BorrowRequestDetail detail,
                                  BorrowDetailSku detailSku, UUID createdBy);

    /**
     * Ghi nhận sự cố LOST cho một SKU cụ thể (BY_SERIAL).
     * Chỉ tạo nếu chưa tồn tại (idempotent theo detail + SKU + type).
     *
     * @param borrowRequest đơn mượn
     * @param detail        dòng thiết bị
     * @param detailSku     BorrowDetailSku có returnCondition = LOST
     * @param createdBy     UUID người xác nhận, null nếu hệ thống
     */
    void recordLostFromSerial(BorrowRequest borrowRequest, BorrowRequestDetail detail,
                               BorrowDetailSku detailSku, UUID createdBy);

    /**
     * Ghi nhận sự cố DAMAGED cho một số lượng thiết bị BY_QUANTITY.
     * Không có duplicate check theo SKU — mỗi đợt trả là một sự cố riêng.
     *
     * @param borrowRequest đơn mượn
     * @param detail        dòng thiết bị
     * @param quantity      số lượng thiết bị bị hỏng
     * @param createdBy     UUID người xác nhận, null nếu hệ thống
     */
    void recordDamagedFromQuantity(BorrowRequest borrowRequest, BorrowRequestDetail detail,
                                    int quantity, UUID createdBy);

    /**
     * Ghi nhận sự cố LOST cho một số lượng thiết bị BY_QUANTITY.
     * Không có duplicate check theo SKU — mỗi đợt trả là một sự cố riêng.
     *
     * @param borrowRequest đơn mượn
     * @param detail        dòng thiết bị
     * @param quantity      số lượng thiết bị bị mất
     * @param createdBy     UUID người xác nhận, null nếu hệ thống
     */
    void recordLostFromQuantity(BorrowRequest borrowRequest, BorrowRequestDetail detail,
                                 int quantity, UUID createdBy);

    // ─── Admin truy vấn ─────────────────────────────────────────────────────

    /**
     * Lấy lịch sử sự cố của một người mượn (mới nhất trước).
     *
     * @param userId   UUID của người mượn
     * @param type     lọc theo loại sự cố; null = tất cả
     * @param pageable phân trang
     */
    Page<BorrowerIncidentResponse> getIncidentsByUser(UUID userId, BorrowerIncidentType type, Pageable pageable);

    /**
     * Lấy toàn bộ sự cố của mọi người mượn (mới nhất trước).
     *
     * @param type     lọc theo loại sự cố; null = tất cả
     * @param keyword  tìm theo email người mượn; null/blank = không lọc
     * @param pageable phân trang
     */
    Page<BorrowerIncidentResponse> getAllIncidents(BorrowerIncidentType type, String keyword, Pageable pageable);

    /**
     * Lấy danh sách người mượn kèm số sự cố (dùng cho bảng Admin).
     *
     * @param keyword  tìm theo email; null/blank = không lọc
     * @param pageable phân trang
     */
    Page<BorrowerIncidentSummaryResponse> getBorrowerSummaries(String keyword, Pageable pageable);
}
