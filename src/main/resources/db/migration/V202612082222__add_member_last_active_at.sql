ALTER TABLE member
    ADD COLUMN IF NOT EXISTS last_active_at datetime(6) null;
