package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.dto.request.borrow.BorrowExtensionRequestDto;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowExtensionResponse;

import java.util.List;
import java.util.UUID;

/**
 * Gia hạn đơn mượn thiết bị.
 *
 * <p>Khi user gửi yêu cầu gia hạn ({@code expectedReturnDate} → ngày mới), hệ thống kiểm tra
 * tồn kho trong khoảng gia hạn [ngày trả cũ, ngày trả mới) và cho ra một trong bốn kết quả:</p>
 *
 * <ul>
 *   <li><b>APPROVED</b> — không trùng đơn nào, đẩy ngày trả ngay.</li>
 *   <li><b>REJECTED</b> — trùng đơn APPROVED/BORROWED (cam kết cứng), từ chối ngay.</li>
 *   <li><b>IN_CONFLICT</b> — trùng đơn PENDING, tạo xung đột cho admin quyết định.</li>
 *   <li><b>PENDING</b> — chỉ trùng đơn DRAFT, chờ các đơn DRAFT đó được finalize rồi revalidate.</li>
 * </ul>
 */
public interface BorrowExtensionService {

    /** User gửi yêu cầu gia hạn cho đơn mượn đang BORROWED của mình. */
    BorrowExtensionResponse submitExtension(UUID borrowRequestId, UUID userId, BorrowExtensionRequestDto dto);

    /** Xem trước kết quả gia hạn mà không lưu — dùng cho UX trước khi submit. */
    BorrowExtensionResponse previewExtension(UUID borrowRequestId, UUID userId, BorrowExtensionRequestDto dto);

    /** Lịch sử gia hạn của một đơn mượn (chỉ chủ đơn xem được). */
    List<BorrowExtensionResponse> getExtensionsForBorrow(UUID borrowRequestId, UUID userId);

    /**
     * Revalidate các extension đang chờ (PENDING) đúng đơn DRAFT vừa được finalize.
     * Gọi từ các hook chuyển trạng thái đơn mượn (cancel / submit / promote).
     */
    void revalidateWaitingExtensions(UUID finalizedBorrowRequestId);

    /** Quét toàn bộ extension đang PENDING và revalidate — mạng lưới an toàn cho scheduler. */
    void revalidateAllWaiting();

    /**
     * Tự huỷ (REJECT) các extension đang mở của một đơn mượn khi đơn rời trạng thái BORROWED
     * (ví dụ user nộp trả → RETURNING).
     */
    void cancelOpenExtensionsForBorrow(UUID borrowRequestId, String reason);

    /** Áp dụng quyết định DUYỆT gia hạn (dùng bởi module giải quyết xung đột). */
    void applyExtensionApproval(UUID extensionId, UUID adminId, String note);

    /** Áp dụng quyết định TỪ CHỐI gia hạn (dùng bởi module giải quyết xung đột). */
    void applyExtensionRejection(UUID extensionId, UUID adminId, String note);
}
