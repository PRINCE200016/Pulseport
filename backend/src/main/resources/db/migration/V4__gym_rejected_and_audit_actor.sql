-- V4: REJECTED gym status (master plan D2) and audit actor role.

-- gyms.status: add REJECTED (gym registration declined by the Platform Admin).
ALTER TABLE gyms DROP CONSTRAINT IF EXISTS gyms_status_check;
ALTER TABLE gyms ADD CONSTRAINT gyms_status_check CHECK (status IN (
    'PENDING', 'ACTIVE', 'REJECTED', 'GRACE', 'ON_HOLD', 'BLOCKED', 'DELETION_SCHEDULED', 'DELETED'
));

-- audit_logs.actor_role: role of the acting user, or SYSTEM for scheduled jobs (actor_user_id is then NULL).
ALTER TABLE audit_logs ADD COLUMN actor_role VARCHAR(16);
CREATE INDEX idx_audit_logs_action_created ON audit_logs (action, created_at);
