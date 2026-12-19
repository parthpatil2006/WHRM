-- V4: Add password reset token fields to users table
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS password_reset_token       VARCHAR(255) NULL,
    ADD COLUMN IF NOT EXISTS password_reset_expires_at  TIMESTAMPTZ  NULL;
