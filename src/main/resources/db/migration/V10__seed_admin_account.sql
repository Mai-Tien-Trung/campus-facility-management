-- Default admin account
-- IMPORTANT: Change password after first deploy
-- BCrypt hash of "Admin@123" — change this before going live
INSERT INTO users (
    id, full_name, email, password_hash, role, must_change_password
) VALUES (
    '00000000-0000-0000-0000-000000000001',
    'System Admin',
    'admin@fe.edu.vn',
    '$2a$10$Sv0NBwNTQRKYkrqiuS1Vs.KKnU9MoSExGslzX37irE3VaydnjT.Su',
    'admin',
    FALSE
) ON CONFLICT (email) DO NOTHING;

-- Seed equipment data for testing
INSERT INTO equipment (id, name, category, description, total_quantity, available_quantity)
VALUES
    ('00000000-0000-0000-0001-000000000001',
     'Epson EB-X41 Projector', 'Projector',
     '3600 lumens, XGA, HDMI/VGA', 3, 3),
    ('00000000-0000-0000-0001-000000000002',
     'Shure Wireless Microphone', 'Audio',
     'Handheld wireless mic, UHF', 5, 5),
    ('00000000-0000-0000-0001-000000000003',
     'Sony ZV-E10 Camera', 'Camera',
     'Mirrorless, 4K, HDMI out', 2, 2);

-- Seed SKUs for projectors
INSERT INTO equipment_skus (equipment_id, sku_code, status) VALUES
    ('00000000-0000-0000-0001-000000000001', 'PRJ-001', 'available'),
    ('00000000-0000-0000-0001-000000000001', 'PRJ-002', 'available'),
    ('00000000-0000-0000-0001-000000000001', 'PRJ-003', 'available');

-- Seed SKUs for microphones
INSERT INTO equipment_skus (equipment_id, sku_code, status) VALUES
    ('00000000-0000-0000-0001-000000000002', 'MIC-001', 'available'),
    ('00000000-0000-0000-0001-000000000002', 'MIC-002', 'available'),
    ('00000000-0000-0000-0001-000000000002', 'MIC-003', 'available'),
    ('00000000-0000-0000-0001-000000000002', 'MIC-004', 'available'),
    ('00000000-0000-0000-0001-000000000002', 'MIC-005', 'available');

-- Seed SKUs for cameras
INSERT INTO equipment_skus (equipment_id, sku_code, status) VALUES
    ('00000000-0000-0000-0001-000000000003', 'CAM-001', 'available'),
    ('00000000-0000-0000-0001-000000000003', 'CAM-002', 'available');
