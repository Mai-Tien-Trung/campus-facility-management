package com.capstone.campus_facility_management.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Chi tiết từng item cần kiểm trong phiếu kiểm kê định kỳ.
 *
 * <p>Được pre-populated tự động khi Admin tạo phiếu ({@code POST /audit-sessions}).
 * Mỗi row đại diện cho 1 đơn vị kiểm kê:</p>
 * <ul>
 *   <li><b>BY_SERIAL:</b>   1 row / SKU — {@code skuId NOT NULL}, {@code countedQuantity NULL}</li>
 *   <li><b>BY_QUANTITY:</b> 1 row / thiết bị — {@code batchId NULL}, {@code skuId NULL}</li>
 * </ul>
 *
 * <p>Không extend BaseEntity vì {@code updated_at} được quản lý bằng
 * {@link PreUpdate} thủ công để kiểm soát chính xác thời điểm cập nhật.</p>
 */
@Entity
@Table(name = "audit_session_items")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditSessionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    @Column(name = "session_id", nullable = false, updatable = false)
    private UUID sessionId;

    @Column(name = "equipment_id", nullable = false, updatable = false)
    private UUID equipmentId;

    /**
     * UUID của lô nhập. NULL với BY_SERIAL và BY_QUANTITY equipment-total item.
     * Một số phiếu cũ theo batch vẫn có thể giữ batchId để complete không bị hỏng.
     */
    @Column(name = "batch_id", updatable = false)
    private UUID batchId;

    // ── BY_SERIAL fields ──────────────────────────────────────────────────────

    /**
     * UUID của SKU cụ thể. NULL với BY_QUANTITY item.
     */
    @Column(name = "sku_id", updatable = false)
    private UUID skuId;

    /**
     * Cache mã barcode SKU (VD: "GOO-D5E3-001").
     * Dùng để lookup nhanh khi Admin quét barcode — tránh JOIN với equipment_skus.
     */
    @Column(name = "sku_code", updatable = false)
    private String skuCode;

    /**
     * Kết quả quét barcode:
     * <ul>
     *   <li>{@code null}  — Chưa xử lý (pre-populated mặc định)</li>
     *   <li>{@code true}  — Admin đã quét / hệ thống auto-confirmed</li>
     *   <li>{@code false} — Không tìm thấy (dự phòng, hiện tại chưa dùng)</li>
     * </ul>
     * Khi complete: {@code null} hoặc {@code false} + {@code isAutoConfirmed=false} = LOST.
     */
    @Column(name = "is_found")
    private Boolean isFound;

    /**
     * {@code true} nếu SKU có trạng thái BORROWED hoặc RESERVED khi tạo phiếu.
     * Hệ thống tự set {@code isFound=true}, Admin không cần quét.
     * API A4 sẽ trả {@code alreadyConfirmed=true} nếu Admin lỡ quét phải SKU này.
     */
    @Column(name = "is_auto_confirmed", nullable = false)
    @Builder.Default
    private boolean isAutoConfirmed = false;

    // ── BY_QUANTITY fields ────────────────────────────────────────────────────

    /**
     * Snapshot số lượng hệ thống tại thời điểm tạo phiếu.
     * BY_QUANTITY equipment-total item dùng số dự kiến có trong kho
     * (total_quantity - số đã bàn giao cho người mượn và chưa trả).
     * Một số phiếu cũ theo batch có thể dùng usable_quantity của lô.
     */
    @Column(name = "system_quantity")
    private Integer systemQuantity;

    /**
     * Số Admin đếm thực tế ngoài kho.
     * {@code null} = Admin chưa nhập hoặc chọn bỏ qua.
     * Khi complete: {@code null} → không tạo audit record (giữ nguyên số lượng hệ thống).
     */
    @Column(name = "counted_quantity")
    private Integer countedQuantity;

    // ── Timestamps ────────────────────────────────────────────────────────────

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = OffsetDateTime.now();
        this.updatedAt = OffsetDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }
}
