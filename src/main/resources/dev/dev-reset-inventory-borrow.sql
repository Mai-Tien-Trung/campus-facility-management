-- =============================================================================
-- Dev reset: wipe transactional data, keep users + equipment_categories + brands
-- Re-seed inventory catalog, stock, sample borrow flow + schedule conflict
-- Run via: mvn spring-boot:run -Dspring-boot.run.profiles=dev-db-reset
-- =============================================================================

-- ── 1. Truncate all tables except preserved master data ─────────────────────
DO $$
DECLARE
    r RECORD;
BEGIN
    FOR r IN (
        SELECT tablename
        FROM pg_tables
        WHERE schemaname = 'public'
          AND tablename NOT IN (
              'users',
              'equipment_categories',
              'equipment_brands',
              'flyway_schema_history'
          )
    ) LOOP
        EXECUTE 'TRUNCATE TABLE ' || quote_ident(r.tablename) || ' RESTART IDENTITY CASCADE';
    END LOOP;
END $$;

-- ── 2. Optional demo lecturers (skip if email already exists) ─────────────────
INSERT INTO users (id, full_name, email, password_hash, role, must_change_password, is_active)
VALUES
    ('00000000-0000-0000-0000-000000000002', 'Nguyễn Văn Giảng', 'lecturer.a@fe.edu.vn',
     '$2a$10$Sv0NBwNTQRKYkrqiuS1Vs.KKnU9MoSExGslzX37irE3VaydnjT.Su', 'user', FALSE, TRUE),
    ('00000000-0000-0000-0000-000000000003', 'Trần Thị Mượn', 'lecturer.b@fe.edu.vn',
     '$2a$10$Sv0NBwNTQRKYkrqiuS1Vs.KKnU9MoSExGslzX37irE3VaydnjT.Su', 'user', FALSE, TRUE)
ON CONFLICT (email) DO NOTHING;

-- Password for demo lecturers = Admin@123 (same hash as admin seed)

-- ── 3. Equipment catalog (V12) ───────────────────────────────────────────────
INSERT INTO equipment (id, name, description, category_id, brand_id, management_type,
                       total_quantity, available_quantity, for_sale_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000001', 'TV sự kiện 75 inch',
     'TCL Google TV QLED 75 inch 4K 75P8K',
     '10000000-0000-0000-0000-000000000006', '20000000-0000-0000-0000-000000000001',
     'BY_SERIAL', 5, 3, 0),
    ('00000000-0000-0000-0002-000000000002', 'Ghế lyly xám', NULL,
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000005',
     'BY_QUANTITY', 80, 80, 0),
    ('00000000-0000-0000-0002-000000000003', 'Ghế gỗ vàng', NULL,
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000005',
     'BY_QUANTITY', 60, 60, 0),
    ('00000000-0000-0000-0002-000000000009', 'Bàn học KT: 40 x 180 (cm)', NULL,
     '10000000-0000-0000-0000-000000000005', '20000000-0000-0000-0000-000000000002',
     'BY_QUANTITY', 40, 40, 0);

-- ── 4. TV serial SKUs (5 units, 2 đang mượn) ────────────────────────────────
INSERT INTO equipment_skus (id, equipment_id, sku_code, status, created_at, updated_at)
VALUES
    ('00000000-0000-0000-0003-000000000001', '00000000-0000-0000-0002-000000000001', 'TVI-CFLT-001', 'AVAILABLE', NOW(), NOW()),
    ('00000000-0000-0000-0003-000000000002', '00000000-0000-0000-0002-000000000001', 'TVI-CFLT-002', 'AVAILABLE', NOW(), NOW()),
    ('00000000-0000-0000-0003-000000000003', '00000000-0000-0000-0002-000000000001', 'TVI-CFLT-003', 'AVAILABLE', NOW(), NOW()),
    ('00000000-0000-0000-0003-000000000004', '00000000-0000-0000-0002-000000000001', 'TVI-CFLT-004', 'BORROWED',  NOW(), NOW()),
    ('00000000-0000-0000-0003-000000000005', '00000000-0000-0000-0002-000000000001', 'TVI-CFLT-005', 'BORROWED',  NOW(), NOW());

INSERT INTO equipment_sku_logs (id, sku_id, from_status, to_status, source, notes, created_at)
VALUES
    (gen_random_uuid(), '00000000-0000-0000-0003-000000000001', NULL, 'AVAILABLE', 'STOCK_IMPORT', 'Nhập kho ban đầu', NOW() - INTERVAL '10 days'),
    (gen_random_uuid(), '00000000-0000-0000-0003-000000000004', 'AVAILABLE', 'BORROWED', 'BORROW_APPROVE', 'Bàn giao — đơn mượn demo A', NOW() - INTERVAL '2 days'),
    (gen_random_uuid(), '00000000-0000-0000-0003-000000000005', 'AVAILABLE', 'BORROWED', 'BORROW_APPROVE', 'Bàn giao — đơn mượn demo A', NOW() - INTERVAL '2 days');

-- ── 5. Borrow request A — OVERDUE (lecturer A, 2 TV, quá hạn trả) ───────────
INSERT INTO borrow_requests (
    id, user_id, event_name, event_location, borrow_date, expected_return_date,
    status, is_urgent, overdue_at, created_at, updated_at
) VALUES (
    '00000000-0000-0000-0004-000000000001',
    '00000000-0000-0000-0000-000000000002',
    'Hội thảo Khoa CNTT',
    'Hội trường A',
    TIMESTAMPTZ '2026-08-17 08:00:00+07',
    TIMESTAMPTZ '2026-08-21 17:00:00+07',
    'OVERDUE', FALSE,
    TIMESTAMPTZ '2026-08-21 18:00:00+07',
    NOW() - INTERVAL '5 days', NOW()
);

INSERT INTO borrow_request_lines (
    id, request_id, equipment_id, quantity, confirmed_by_admin, disapproved_by_admin,
    handover_confirmed_by_admin, outstanding_quantity, return_confirmed_by_admin,
    inventory_deducted, deducted_quantity, created_at, updated_at
) VALUES (
    '00000000-0000-0000-0004-000000000011',
    '00000000-0000-0000-0004-000000000001',
    '00000000-0000-0000-0002-000000000001',
    2, TRUE, FALSE, TRUE, 2, FALSE, FALSE, 0, NOW() - INTERVAL '3 days', NOW()
);

INSERT INTO borrow_items (id, borrow_request_detail_id, sku_id, return_confirmed_by_admin, created_at, updated_at)
VALUES
    ('00000000-0000-0000-0004-000000000021', '00000000-0000-0000-0004-000000000011',
     '00000000-0000-0000-0003-000000000004', FALSE, NOW() - INTERVAL '2 days', NOW()),
    ('00000000-0000-0000-0004-000000000022', '00000000-0000-0000-0004-000000000011',
     '00000000-0000-0000-0003-000000000005', FALSE, NOW() - INTERVAL '2 days', NOW());

-- ── 6. Borrow request B — PENDING (lecturer B, 2 TV, chồng lịch gia hạn) ───
INSERT INTO borrow_requests (
    id, user_id, event_name, event_location, borrow_date, expected_return_date,
    status, is_urgent, created_at, updated_at
) VALUES (
    '00000000-0000-0000-0004-000000000002',
    '00000000-0000-0000-0000-000000000003',
    'Workshop UX Design',
    'Phòng B201',
    TIMESTAMPTZ '2026-08-24 08:00:00+07',
    TIMESTAMPTZ '2026-08-26 17:00:00+07',
    'PENDING', FALSE, NOW() - INTERVAL '1 day', NOW()
);

INSERT INTO borrow_request_lines (
    id, request_id, equipment_id, quantity, confirmed_by_admin, disapproved_by_admin,
    handover_confirmed_by_admin, outstanding_quantity, return_confirmed_by_admin,
    inventory_deducted, deducted_quantity, created_at, updated_at
) VALUES (
    '00000000-0000-0000-0004-000000000012',
    '00000000-0000-0000-0004-000000000002',
    '00000000-0000-0000-0002-000000000001',
    2, FALSE, FALSE, FALSE, 2, FALSE, FALSE, 0, NOW() - INTERVAL '1 day', NOW()
);

-- ── 6b. Borrow request C — APPROVED chờ nhận (lecturer B, bị chặn bởi đơn OVERDUE A) ─
INSERT INTO borrow_requests (
    id, user_id, event_name, event_location, borrow_date, expected_return_date,
    status, is_urgent, created_at, updated_at
) VALUES (
    '00000000-0000-0000-0004-000000000003',
    '00000000-0000-0000-0000-000000000003',
    'Hackathon — chờ nhận thiết bị',
    'Phòng C301',
    TIMESTAMPTZ '2026-08-22 08:00:00+07',
    TIMESTAMPTZ '2026-08-24 17:00:00+07',
    'APPROVED', FALSE, NOW() - INTERVAL '6 hours', NOW()
);

INSERT INTO borrow_request_lines (
    id, request_id, equipment_id, quantity, confirmed_by_admin, disapproved_by_admin,
    handover_confirmed_by_admin, outstanding_quantity, return_confirmed_by_admin,
    inventory_deducted, deducted_quantity, created_at, updated_at
) VALUES (
    '00000000-0000-0000-0004-000000000013',
    '00000000-0000-0000-0004-000000000003',
    '00000000-0000-0000-0002-000000000001',
    2, TRUE, FALSE, FALSE, 0, FALSE, FALSE, 0, NOW() - INTERVAL '6 hours', NOW()
);

-- ── 7. Extension IN_CONFLICT on request A ───────────────────────────────────
INSERT INTO borrow_extension_requests (
    id, borrow_request_id, user_id, original_return_date, new_return_date,
    reason, status, created_at, updated_at
) VALUES (
    '00000000-0000-0000-0005-000000000001',
    '00000000-0000-0000-0004-000000000001',
    '00000000-0000-0000-0000-000000000002',
    TIMESTAMPTZ '2026-08-21 17:00:00+07',
    TIMESTAMPTZ '2026-08-27 17:00:00+07',
    'Sự kiện kéo dài thêm 2 ngày',
    'IN_CONFLICT', NOW() - INTERVAL '12 hours', NOW()
);

-- ── 8. Schedule conflict (OPEN) — thiếu 1 TV vì request B cần 2, kho còn 3 ─
INSERT INTO borrow_schedule_conflicts (
    id, extension_id, equipment_id, status,
    overlap_start, overlap_end, shortage, total_demand, effective_supply,
    created_at, updated_at
) VALUES (
    '00000000-0000-0000-0005-000000000002',
    '00000000-0000-0000-0005-000000000001',
    '00000000-0000-0000-0002-000000000001',
    'OPEN',
    TIMESTAMPTZ '2026-08-24 08:00:00+07',
    TIMESTAMPTZ '2026-08-26 17:00:00+07',
    1, 4, 3,
    NOW() - INTERVAL '12 hours', NOW()
);

INSERT INTO borrow_schedule_conflict_participants (
    id, conflict_id, participant_type, borrow_request_id, detail_id, requested_quantity,
    created_at, updated_at
) VALUES
    (gen_random_uuid(), '00000000-0000-0000-0005-000000000002', 'EXTENSION',
     '00000000-0000-0000-0004-000000000001', '00000000-0000-0000-0004-000000000011', 2,
     NOW(), NOW()),
    (gen_random_uuid(), '00000000-0000-0000-0005-000000000002', 'PENDING_DETAIL',
     '00000000-0000-0000-0004-000000000002', '00000000-0000-0000-0004-000000000012', 2,
     NOW(), NOW());

-- ── 9. Borrow history snapshots ───────────────────────────────────────────
INSERT INTO borrow_request_histories (
    id, borrow_request_id, action, from_status, to_status, description, created_at
) VALUES
    (gen_random_uuid(), '00000000-0000-0000-0004-000000000001', 'SUBMITTED', 'DRAFT', 'PENDING',
     'Người mượn gửi đơn', NOW() - INTERVAL '3 days'),
    (gen_random_uuid(), '00000000-0000-0000-0004-000000000001', 'APPROVED', 'PENDING', 'APPROVED',
     'Admin duyệt đơn mượn', NOW() - INTERVAL '2 days 12 hours'),
    (gen_random_uuid(), '00000000-0000-0000-0004-000000000001', 'HANDOVER_COLLECTED', 'APPROVED', 'BORROWED',
     'Đã bàn giao thiết bị', NOW() - INTERVAL '4 days'),
    (gen_random_uuid(), '00000000-0000-0000-0004-000000000001', 'MARKED_OVERDUE', 'BORROWED', 'OVERDUE',
     'Scheduler đánh dấu quá hạn trả', TIMESTAMPTZ '2026-08-21 18:00:00+07'),
    (gen_random_uuid(), '00000000-0000-0000-0004-000000000003', 'SUBMITTED', 'DRAFT', 'PENDING',
     'Người mượn gửi đơn', NOW() - INTERVAL '8 hours'),
    (gen_random_uuid(), '00000000-0000-0000-0004-000000000003', 'APPROVED', 'PENDING', 'APPROVED',
     'Admin duyệt — chờ bàn giao kho', NOW() - INTERVAL '6 hours');

-- ── 10. OVERDUE incident (borrower A) ───────────────────────────────────────
INSERT INTO borrower_incidents (
    id, user_id, borrow_request_id, equipment_id, type, quantity, description,
    occurred_at, created_at, updated_at
) VALUES (
    gen_random_uuid(),
    '00000000-0000-0000-0000-000000000002',
    '00000000-0000-0000-0004-000000000001',
    '00000000-0000-0000-0002-000000000001',
    'OVERDUE', 2,
    'Quá hạn trả 2 TV — đơn Hackathon chờ nhận thiết bị bị ảnh hưởng',
    TIMESTAMPTZ '2026-08-21 18:00:00+07', NOW(), NOW()
);
