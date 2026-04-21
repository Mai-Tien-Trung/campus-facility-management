-- ============================================================
-- V12: Reseed Equipment with Real Data
-- - Remove incorrect seed equipment (Epson, Shure, Sony)
-- - Remove their SKUs
-- - Remove unused categories (Projector, Audio, Camera)
-- - Insert real equipment catalog with correct management_type
-- ============================================================

-- ── 1. DELETE WRONG SEED DATA ────────────────────────────────
-- Must delete SKUs first due to FK constraint
DELETE FROM equipment_skus
WHERE equipment_id IN (
    '00000000-0000-0000-0001-000000000001',
    '00000000-0000-0000-0001-000000000002',
    '00000000-0000-0000-0001-000000000003'
);

DELETE FROM equipment
WHERE id IN (
    '00000000-0000-0000-0001-000000000001',
    '00000000-0000-0000-0001-000000000002',
    '00000000-0000-0000-0001-000000000003'
);

-- ── 2. REMOVE UNUSED CATEGORIES ──────────────────────────────
DELETE FROM equipment_categories
WHERE id IN (
    '10000000-0000-0000-0000-000000000001',  -- Projector
    '10000000-0000-0000-0000-000000000002',  -- Audio
    '10000000-0000-0000-0000-000000000003'   -- Camera
);

-- ── 3. SEED REAL EQUIPMENT CATALOG ───────────────────────────
-- Categories reference (from V11 seed, keepers):
--   '10000000-0000-0000-0000-000000000004'  Chair
--   '10000000-0000-0000-0000-000000000005'  Table
--   '10000000-0000-0000-0000-000000000006'  TV
--   '10000000-0000-0000-0000-000000000007'  Tableware  (Khăn, Khay, Ly)
--   '10000000-0000-0000-0000-000000000008'  Decoration (Hoa)
--   '10000000-0000-0000-0000-000000000009'  Whiteboard (Bảng)
--   '10000000-0000-0000-0000-000000000010'  Shelf      (Kệ)
--
-- Brands reference (from V11 seed):
--   '20000000-0000-0000-0000-000000000001'  TCL
--   '20000000-0000-0000-0000-000000000002'  The One
--   '20000000-0000-0000-0000-000000000003'  Xuân Hoà
--   '20000000-0000-0000-0000-000000000004'  Ocean
--   '20000000-0000-0000-0000-000000000005'  Gia công xưởng
--   '20000000-0000-0000-0000-000000000006'  N/A

-- TV — by_serial (thiết bị điện tử đắt tiền, track từng unit qua QR code)
INSERT INTO equipment (id, name, description, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES (
    '00000000-0000-0000-0002-000000000001',
    'TV sự kiện 75 inch',
    'TCL Google TV QLED 75 inch 4K 75P8K',
    '10000000-0000-0000-0000-000000000006',
    '20000000-0000-0000-0000-000000000001',
    'by_serial', 0, 0
);

-- GHE (Chairs) — by_quantity
INSERT INTO equipment (id, name, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000002', 'Ghế lyly xám',
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000005', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000003', 'Ghế gỗ vàng',
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000005', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000004', 'Ghế nệm cam - lưng tựa đen (The One)',
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000002', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000005', 'Ghế nệm cam - lưng tựa đen (Xuân Hoà)',
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000003', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000006', 'Ghế nhựa ngoài trời',
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000002', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000007', 'Ghế nệm da',
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000002', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000008', 'Ghế nệm lưới',
     '10000000-0000-0000-0000-000000000004', '20000000-0000-0000-0000-000000000002', 'by_quantity', 0, 0);

-- BAN (Tables) — by_quantity
INSERT INTO equipment (id, name, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000009', 'Bàn học KT: 40 x 180 (cm)',
     '10000000-0000-0000-0000-000000000005', '20000000-0000-0000-0000-000000000002', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000010', 'Bàn học KT 60 x 120 (cm) - màu cam',
     '10000000-0000-0000-0000-000000000005', '20000000-0000-0000-0000-000000000002', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000011', 'Bàn học KT 60 x 120 (cm) - màu xám',
     '10000000-0000-0000-0000-000000000005', '20000000-0000-0000-0000-000000000002', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000012', 'Bàn bar',
     '10000000-0000-0000-0000-000000000005', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0);

-- KHAN (Linens/Tablecloths) — by_quantity
INSERT INTO equipment (id, name, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000013', 'Khăn bàn trắng thường',
     '10000000-0000-0000-0000-000000000007', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000014', 'Khăn bàn trắng xếp ly',
     '10000000-0000-0000-0000-000000000007', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000015', 'Khăn đỏ lót khay',
     '10000000-0000-0000-0000-000000000007', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0);

-- KHAY (Trays) — by_quantity
INSERT INTO equipment (id, name, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000016', 'Khay inox',
     '10000000-0000-0000-0000-000000000007', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0);

-- HOA (Decoration) — by_quantity
INSERT INTO equipment (id, name, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000017', 'Hoa để bàn',
     '10000000-0000-0000-0000-000000000008', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0);

-- BANG (Boards & Signage) — by_quantity
INSERT INTO equipment (id, name, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000018', 'Bảng tên để bàn loại nhỏ',
     '10000000-0000-0000-0000-000000000009', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000019', 'Bảng Flipchart',
     '10000000-0000-0000-0000-000000000009', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000020', 'Bảng trắng di động KT: 120 x 160 (cm)',
     '10000000-0000-0000-0000-000000000009', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0);

-- KHAC (Shelves) — by_quantity
INSERT INTO equipment (id, name, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000021', 'Kệ gỗ 2 ngăn',
     '10000000-0000-0000-0000-000000000010', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000022', 'Kệ sứ 3 ngăn loại chữ nhật',
     '10000000-0000-0000-0000-000000000010', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000023', 'Kệ sứ 3 ngăn loại tròn',
     '10000000-0000-0000-0000-000000000010', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000024', 'Kệ sứ 3 ngăn loại vuông',
     '10000000-0000-0000-0000-000000000010', '20000000-0000-0000-0000-000000000006', 'by_quantity', 0, 0);

-- LY (Glassware) — by_quantity
INSERT INTO equipment (id, name, category_id, brand_id, management_type, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0002-000000000025', 'Ly rocks',
     '10000000-0000-0000-0000-000000000007', '20000000-0000-0000-0000-000000000004', 'by_quantity', 0, 0),
    ('00000000-0000-0000-0002-000000000026', 'Ly flute',
     '10000000-0000-0000-0000-000000000007', '20000000-0000-0000-0000-000000000004', 'by_quantity', 0, 0);
