package com.capstone.campus_facility_management.service;

import com.capstone.campus_facility_management.common.enums.BorrowStatus;
import com.capstone.campus_facility_management.dto.response.borrow.BorrowResponse;
import com.capstone.campus_facility_management.entity.BorrowRequest;
import com.capstone.campus_facility_management.mapper.BorrowRequestMapper;
import com.capstone.campus_facility_management.repository.BorrowRequestRepository;
import com.capstone.campus_facility_management.service.implement.BorrowUserServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Khoá tập trạng thái mà `/borrow-requests/history` được phép trả về.
 *
 * <p>Trước 19/08/2026 tập này thiếu {@link BorrowStatus#CANCELLED}: user tự hủy
 * đơn xong thì đơn biến mất khỏi cả trang đang mượn lẫn trang lịch sử, không màn
 * nào tra lại được. Hằng số nằm private trong service nên không có gì cản việc ai
 * đó sửa lại — mấy test dưới đây bắt trọn danh sách truyền xuống repository.</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BorrowHistoryStatusesTest {

    private static final UUID REQUESTER_ID = UUID.randomUUID();

    @Mock private BorrowRequestRepository borrowRequestRepository;
    @Mock private BorrowRequestMapper borrowRequestMapper;

    @InjectMocks private BorrowUserServiceImpl service;

    /** Gọi endpoint rồi bắt lại danh sách status service truyền xuống repository. */
    private List<BorrowStatus> capturedStatuses() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<BorrowRequest> empty = new PageImpl<>(List.of());
        when(borrowRequestRepository.findHistoryByRequesterId(eq(REQUESTER_ID), any(), any()))
                .thenReturn(empty);

        service.getBorrowHistory(REQUESTER_ID, pageable);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<BorrowStatus>> captor = ArgumentCaptor.forClass(List.class);
        verify(borrowRequestRepository)
                .findHistoryByRequesterId(eq(REQUESTER_ID), captor.capture(), eq(pageable));
        return captor.getValue();
    }

    @Test
    void lichSuPhaiChuaDonDaHuy() {
        // Lỗi gốc: hủy đơn xong là mất dấu vĩnh viễn.
        assertTrue(capturedStatuses().contains(BorrowStatus.CANCELLED));
    }

    @Test
    void lichSuPhaiChuaDuCacTrangThaiKetThuc() {
        List<BorrowStatus> statuses = capturedStatuses();

        assertTrue(statuses.contains(BorrowStatus.RETURNED));
        assertTrue(statuses.contains(BorrowStatus.NOT_COLLECTED));
        assertTrue(statuses.contains(BorrowStatus.REJECTED));
    }

    @Test
    void lichSuKhongChuaDonChuaKetThuc() {
        List<BorrowStatus> statuses = capturedStatuses();

        // APPROVED từng lọt vào đây — đơn mới duyệt còn đang chờ tới lấy thiết bị.
        assertFalse(statuses.contains(BorrowStatus.APPROVED));
        assertFalse(statuses.contains(BorrowStatus.DRAFT));
        assertFalse(statuses.contains(BorrowStatus.PENDING));
        // Quá hạn / đang mượn / đang trả → vẫn là đơn đang xử lý.
        assertFalse(statuses.contains(BorrowStatus.OVERDUE));
        assertFalse(statuses.contains(BorrowStatus.BORROWED));
        assertFalse(statuses.contains(BorrowStatus.RETURNING));
    }
}
