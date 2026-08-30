ALTER TABLE users
    ADD COLUMN IF NOT EXISTS is_super_admin BOOLEAN NOT NULL DEFAULT FALSE;

-- Giữ nguyên khả năng quản lý tài khoản cho các Admin đã tồn tại trước khi
-- có phân cấp. Các tài khoản Admin tạo mới sau migration mặc định là Sub Admin.
UPDATE users
SET is_super_admin = TRUE
WHERE LOWER(role) = 'admin';

ALTER TABLE users
    DROP CONSTRAINT IF EXISTS ck_users_super_admin_role;

ALTER TABLE users
    ADD CONSTRAINT ck_users_super_admin_role
        CHECK (is_super_admin = FALSE OR LOWER(role) = 'admin');

COMMENT ON COLUMN users.is_super_admin IS
    'TRUE = được quản lý/tạo tài khoản; chỉ hợp lệ với role admin.';
