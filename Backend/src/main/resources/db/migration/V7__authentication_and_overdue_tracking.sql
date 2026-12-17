ALTER TABLE users ADD COLUMN auth_version bigint NOT NULL DEFAULT 0;
ALTER TABLE reservation ADD COLUMN overdue_notified_at timestamptz;

-- Existing overdue transitions have already been processed by the previous scheduler.
UPDATE reservation SET overdue_notified_at = updated_at WHERE status = 'OVERDUE';
