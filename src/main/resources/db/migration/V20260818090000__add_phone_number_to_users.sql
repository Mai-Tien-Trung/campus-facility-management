ALTER TABLE users
    ADD COLUMN IF NOT EXISTS phone_number VARCHAR(30);

COMMENT ON COLUMN users.phone_number IS 'Optional contact phone number editable by the user from profile.';
