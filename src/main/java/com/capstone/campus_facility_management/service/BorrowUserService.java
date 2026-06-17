package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowCreateRequest;
import com.capstone.campus_facility_management.dto.request.borrow.BorrowUpdateRequest;
import com.capstone.campus_facility_management.dto.request.returnEquipments.ReturnEquipmentRequest;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.UUID;

/**
 * User-facing borrow operations.
 * Used exclusively by {@link com.capstone.campus_facility_management.controller.BorrowRequestController}.
 */
public interface BorrowUserService {

    /**
     * Tạo đơn mượn thiết bị mới — bắt đầu ở trạng thái DRAFT.
     *
     * <p>DRAFT chiếm slot theo thời gian ngay khi tạo (tính vào overlappingDemand),
     * nhưng KHÔNG lock kho vật lý (availableQuantity / SKU RESERVED).
     * Inventory chỉ bị trừ khi admin xác nhận từng dòng (confirmBorrowDetail).</p>
     *
     * <p>Hard-block: nếu tổng demand trong khung giờ đã đạt totalQuantity → 409.</p>
     *
     * @param request     payload từ controller đã qua @Valid
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     */
    BorrowResponse createBorrowRequest(BorrowCreateRequest request, UUID requesterId);

    /**
     * Lấy danh sách đơn mượn của chính user đang đăng nhập (phân trang).
     *
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     * @param status      lọc theo trạng thái; null = trả tất cả
     * @param pageable    phân trang và sắp xếp
     */
    Page<BorrowResponse> getMyBorrowRequests(UUID requesterId, BorrowStatus status, Pageable pageable);

    /**
     * Lấy chi tiết một đơn mượn theo ID.
     * Chỉ trả về nếu đơn thuộc về requesterId — ngăn user xem đơn của người khác.
     *
     * @param id          UUID của đơn mượn
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     */
    BorrowResponse getBorrowRequestById(UUID id, UUID requesterId);

    /**
     * Cập nhật đơn mượn — chỉ cho phép khi status = DRAFT và còn trong cửa sổ chỉnh sửa.
     * Slot cũ giải phóng, slot mới được chiếm qua time-window check.
     * Không có thay đổi kho vật lý (inventory chưa bị lock tại DRAFT).
     *
     * @param id          UUID của đơn mượn
     * @param request     payload mới
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     */
    BorrowResponse updateBorrowRequest(UUID id, BorrowUpdateRequest request, UUID requesterId);

    /**
     * Huỷ đơn mượn — chỉ cho phép khi status = DRAFT và còn trong cửa sổ chỉnh sửa.
     * Slot theo thời gian tự giải phóng; không cần release kho vật lý (chưa bị lock).
     *
     * @param id          UUID của đơn mượn
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     */
    void cancelBorrowRequest(UUID id, UUID requesterId);

    /**
     * User chủ động gửi đơn DRAFT lên admin ngay lập tức, không cần đợi hết 30 phút.
     * DRAFT → PENDING; admin được thông báo; đơn bị khóa (không sửa/hủy được nữa).
     *
     * @param id          UUID của đơn mượn
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     * @return BorrowResponse cập nhật với status = PENDING và editDeadline = null
     */
    BorrowResponse submitDraftRequest(UUID id, UUID requesterId);

    /**
     * Lấy lịch sử mượn của user — trả các đơn ở trạng thái APPROVED, BORROWED,
     * RETURNING, RETURNED, REJECTED (loại PENDING và CANCELLED).
     *
     * @param requesterId UUID của user
     * @param pageable    phân trang
     */
    Page<BorrowResponse> getBorrowHistory(UUID requesterId, Pageable pageable);

    /**
     * User nộp đơn trả thiết bị.
     * Điều kiện: đơn đang ở trạng thái APPROVED hoặc BORROWED.
     * Kết quả: trạng thái chuyển sang RETURNING; ảnh + tình trạng được lưu vào từng dòng.
     * Số lượng / SKU chưa được hoàn trả — chờ admin confirm.
     *
     * @param requestId   UUID của đơn mượn
     * @param requesterId UUID người dùng đang đăng nhập (trích từ JWT)
     * @param request     payload JSON chứa thông tin từng dòng thiết bị
     * @param imageFiles  Map các file ảnh, key = "image_<detailId>"
     */
    BorrowResponse returnEquipment(UUID requestId, UUID requesterId,
                                   ReturnEquipmentRequest request,
                                   Map<String, MultipartFile> imageFiles);
}
