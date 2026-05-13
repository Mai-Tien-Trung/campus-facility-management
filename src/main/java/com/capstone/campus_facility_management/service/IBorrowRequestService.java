package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.request.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.request.BorrowUpdateRequest;
import com.capstone.campus_facility_management.dto.response.BorrowResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface IBorrowRequestService {

    /**
     * Tạo đơn mượn thiết bị mới.
     *
     * <ul>
     *   <li>BY_SERIAL — người dùng chọn đích danh từng SKU; hệ thống lock SKU và
     *       chuyển trạng thái AVAILABLE → RESERVED ngay khi tạo đơn.</li>
     *   <li>BY_QUANTITY — hệ thống trừ available_quantity; không sinh SKU.</li>
     * </ul>
     *
     * @param request     payload từ controller đã qua @Valid
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     * @return BorrowResponse với đầy đủ nested detail và SKU đã được gán
     */
    BorrowResponse createBorrowRequest(BorrowCreateRequest request, UUID requesterId);

    /**
     * Lấy danh sách đơn mượn của chính user đang đăng nhập (phân trang).
     *
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     * @param status      lọc theo trạng thái; null = trả tất cả
     * @param pageable    phân trang và sắp xếp
     * @return Page&lt;BorrowResponse&gt; với nested detail
     */
    Page<BorrowResponse> getMyBorrowRequests(UUID requesterId, BorrowStatus status, Pageable pageable);

    /**
     * Lấy chi tiết một đơn mượn theo ID.
     * Chỉ trả về nếu đơn thuộc về requesterId — ngăn user xem đơn của người khác.
     *
     * @param id          UUID của đơn mượn
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     * @return BorrowResponse đầy đủ nested detail và SKU
     * @throws com.capstone.campus_facility_management.exception.ResourceNotFoundException nếu không tìm thấy
     * @throws com.capstone.campus_facility_management.exception.BadRequestException nếu không phải chủ đơn
     */
    BorrowResponse getBorrowRequestById(UUID id, UUID requesterId);

    /**
     * Cập nhật đơn mượn — chỉ cho phép khi status = PENDING.
     * Giải phóng toàn bộ SKU/số lượng cũ rồi xử lý lại từ đầu với dữ liệu mới.
     *
     * @param id          UUID của đơn mượn
     * @param request     payload mới
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     * @return BorrowResponse đã được cập nhật
     */
    BorrowResponse updateBorrowRequest(UUID id, BorrowUpdateRequest request, UUID requesterId);

    /**
     * Huỷ đơn mượn — chỉ cho phép khi status = PENDING.
     * Giải phóng SKU/số lượng đã đặt chỗ và đặt status = CANCELLED.
     *
     * @param id          UUID của đơn mượn
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     */
    void cancelBorrowRequest(UUID id, UUID requesterId);
}
