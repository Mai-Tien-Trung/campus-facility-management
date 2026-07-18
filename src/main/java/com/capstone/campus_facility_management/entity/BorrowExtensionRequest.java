package com.capstone.campus_facility_management.entity;

import com.capstone.campus_facility_management.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLRestriction;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Yêu cầu gia hạn đơn mượn — user xin đẩy {@code expectedReturnDate} ra thêm.
 *
 * <p>Kết quả có thể là:
 * <ul>
 *   <li>{@code APPROVED} — không có xung đột, đẩy ngày trả ngay.</li>
 *   <li>{@code PENDING}   — chỉ trùng với đơn DRAFT, chờ các đơn đó được xử lý xong.</li>
 *   <li>{@code IN_CONFLICT} — trùng với đơn PENDING, tạo xung đột để admin quyết định.</li>
 *   <li>{@code REJECTED}  — trùng với đơn APPROVED/BORROWED, hoặc bị admin từ chối.</li>
 * </ul>
 */
@Entity
@Table(name = "borrow_extension_requests")
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BorrowExtensionRequest extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "borrow_request_id", nullable = false)
    private BorrowRequest borrowRequest;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    /** Snapshot ngày trả tại thời điểm gửi — giữ nguyên kể cả khi borrow đổi về sau. */
    @Column(name = "original_return_date", nullable = false)
    private OffsetDateTime originalReturnDate;

    @Column(name = "new_return_date", nullable = false)
    private OffsetDateTime newReturnDate;

    @Column(name = "reason", length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private ExtensionStatus status = ExtensionStatus.PENDING;

    @Column(name = "reject_reason", length = 500)
    private String rejectReason;

    @Column(name = "decided_at")
    private OffsetDateTime decidedAt;

    /** Admin đã quyết định (null nếu do hệ thống tự duyệt/từ chối). */
    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    public enum ExtensionStatus {
        PENDING,
        IN_CONFLICT,
        APPROVED,
        REJECTED
    }
}
