UPDATE equipment_categories
SET name = 'Ghế',
    description = 'Các loại ghế sử dụng trong trường và sự kiện'
WHERE id = '10000000-0000-0000-0000-000000000004';

UPDATE equipment_categories
SET name = 'Bàn',
    description = 'Các loại bàn học, bàn làm việc và bàn sự kiện'
WHERE id = '10000000-0000-0000-0000-000000000005';

UPDATE equipment_categories
SET name = 'TV và màn hình',
    description = 'TV, màn hình và thiết bị hiển thị'
WHERE id = '10000000-0000-0000-0000-000000000006';

UPDATE equipment_categories
SET name = 'Dụng cụ sự kiện',
    description = 'Ly, khay, khăn bàn và các dụng cụ phục vụ sự kiện'
WHERE id = '10000000-0000-0000-0000-000000000007';

UPDATE equipment_categories
SET name = 'Đồ trang trí',
    description = 'Hoa, bảng tên và vật dụng trang trí'
WHERE id = '10000000-0000-0000-0000-000000000008';

UPDATE equipment_categories
SET name = 'Bảng',
    description = 'Bảng trắng, bảng di động và bảng flipchart'
WHERE id = '10000000-0000-0000-0000-000000000009';

UPDATE equipment_categories
SET name = 'Kệ',
    description = 'Các loại kệ lưu trữ và trưng bày'
WHERE id = '10000000-0000-0000-0000-000000000010';

UPDATE equipment
SET brand_id = NULL
WHERE brand_id = '20000000-0000-0000-0000-000000000006';

DELETE FROM equipment_brands
WHERE id = '20000000-0000-0000-0000-000000000006';
