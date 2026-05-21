package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.request.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.request.BorrowDisapproveDetailRequest;
import com.capstone.campus_facility_management.dto.request.BorrowUpdateRequest;
import com.capstone.campus_facility_management.dto.request.ConfirmReturnDetailRequest;
import com.capstone.campus_facility_management.dto.request.ReturnEquipmentRequest;
import com.capstone.campus_facility_management.dto.response.BorrowResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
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

    /**
     * Admin — lấy tất cả đơn mượn của mọi user (phân trang, có filter).
     *
     * @param status    lọc theo trạng thái; null = tất cả
     * @param keyword   tìm theo tên / email requester (optional)
     * @param pageable  phân trang
     */
    Page<BorrowResponse> getAllBorrowRequests(BorrowStatus status, String keyword, Pageable pageable);

    /**
     * Lấy lịch sử mượn của user — trả các đơn ở trạng thái APPROVED, BORROWED,
     * RETURNING, RETURNED, REJECTED (loại PENDING và CANCELLED).
     *
     * @param requesterId UUID của user
     * @param pageable    phân trang
     */
    Page<BorrowResponse> getBorrowHistory(UUID requesterId, Pageable pageable);

    /**
     * Admin — xác nhận một dòng thiết bị trong đơn mượn.
     * Khi tất cả dòng đều confirmed → đơn chuyển sang APPROVED.
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị cần xác nhận
     * @return BorrowResponse cập nhật
     */
    BorrowResponse confirmBorrowDetail(UUID requestId, UUID detailId);

    /**
     * User nộp đơn trả thiết bị.
     * Điều kiện: đơn đang ở trạng thái BORROWED.
     * Kết quả: trạng thái chuyển sang RETURNING; ảnh + tình trạng được lưu vào từng dòng.
     * Số lượng / SKU chưa được hoàn trả — chờ admin confirm.
     *
     * @param requestId  UUID của đơn mượn
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     * @param request    payload JSON chứa thông tin từng dòng thiết bị
     * @param imageFiles Map các file ảnh, key = "image_<detailId>"
     * @return BorrowResponse cập nhật với trạng thái RETURNING
     */
    BorrowResponse returnEquipment(UUID requestId, UUID requesterId,
                                   ReturnEquipmentRequest request,
                                   Map<String, MultipartFile> imageFiles);

    /**
     * Admin — xác nhận trả từng dòng thiết bị sau khi kiểm tra tình trạng.
     *
     * <ul>
     *   <li>Đơn phải ở trạng thái RETURNING.</li>
     *   <li>Admin có thể ghi đè tình trạng user báo cáo (finalCondition / skuConditions).</li>
     *   <li>Giải phóng inventory của dòng vừa xác nhận:
     *       BY_SERIAL → SKU chuyển sang AVAILABLE / DAMAGED / LOST tuỳ condition;
     *       BY_QUANTITY → cộng lại available_quantity.</li>
     *   <li>Khi TẤT CẢ các dòng confirmed đều đã returnConfirmedByAdmin → đơn → RETURNED.</li>
     * </ul>
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị
     * @param request   thông tin xác nhận (optional override condition + note)
     * @return BorrowResponse cập nhật
     */
    BorrowResponse confirmReturnDetail(UUID requestId, UUID detailId, ConfirmReturnDetailRequest request);

    /**
     * Admin — từ chối một dòng thiết bị trong đơn mượn.
     * Logic cuối sau khi tất cả dòng có quyết định:
     *   - Ít nhất 1 confirmed  → APPROVED (chấp nhận các mặt hàng còn lại)
     *   - Tất cả disapproved   → REJECTED + giải phóng toàn bộ inventory
     *
     * @param requestId UUID của đơn mượn
     * @param detailId  UUID của dòng thiết bị cần từ chối
     * @param request   ghi chú lý do từ chối
     * @return BorrowResponse cập nhật
     */
    BorrowResponse disapproveBorrowDetail(UUID requestId, UUID detailId, BorrowDisapproveDetailRequest request);
}
