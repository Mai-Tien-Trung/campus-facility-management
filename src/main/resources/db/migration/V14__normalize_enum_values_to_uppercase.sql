-- ============================================================
-- V14: Normalize enum values to UPPERCASE
-- Lý do: Enum Java (ManagementType, SkuStatus) dùng UPPERCASE
-- nhưng data cũ trong DB đang lưu lowercase.
-- Fix: DROP constraint cũ → UPPER() data → ADD constraint mới
-- ⚠️ Thứ tự quan trọng: phải DROP trước khi UPDATE
-- ============================================================

-- ── BƯỚC 1: DROP constraint cũ (lowercase) ───────────────────
-- Phải DROP trước khi UPDATE, vì PostgreSQL validate constraint
-- ngay tại thời điểm UPDATE — sẽ bị chặn nếu còn constraint cũ.

ALTER TABLE equipment
    DROP CONSTRAINT IF EXISTS equipment_management_type_check;

ALTER TABLE equipment_skus
    DROP CONSTRAINT IF EXISTS equipment_skus_status_check;

-- ── BƯỚC 2: Uppercase toàn bộ data ───────────────────────────
UPDATE equipment
SET management_type = UPPER(management_type)
WHERE management_type IS NOT NULL
  AND management_type != UPPER(management_type);

UPDATE equipment_skus
SET status = UPPER(status)
WHERE status IS NOT NULL
  AND status != UPPER(status);

-- ── BƯỚC 3: ADD constraint mới với giá trị UPPERCASE ─────────
ALTER TABLE equipment
    ADD CONSTRAINT equipment_management_type_check
        CHECK (management_type IN ('BY_SERIAL', 'BY_QUANTITY'));

ALTER TABLE equipment_skus
    ADD CONSTRAINT equipment_skus_status_check
        CHECK (status IN (
            'AVAILABLE',
            'RESERVED',
            'BORROWED',
            'MAINTENANCE',
            'DAMAGED',
            'LOST'
        ));

