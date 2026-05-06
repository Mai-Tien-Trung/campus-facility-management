package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.response.BorrowResponse;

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
}
