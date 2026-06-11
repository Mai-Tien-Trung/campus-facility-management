-- Add avatar_url column to users table if not exists
ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_url VARCHAR(255);
