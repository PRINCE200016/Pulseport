-- V13: data rights and gym deletion (spec 4.9, 7.7, 12.1; M6.2).

-- 1. account_deletion_requests: a member asks for their account to be deleted; the Gym Owner or the
--    member's current Branch Admin approves (the account is anonymised) or rejects it. The branch is
--    not stored: staff scope follows the member's current branch (D5).
CREATE TABLE account_deletion_requests (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'DONE', 'REJECTED')),
    reason VARCHAR(500),
    requested_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    processed_at TIMESTAMPTZ,
    processed_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    rejection_reason VARCHAR(500),
    CONSTRAINT chk_account_deletion_processed CHECK ((status = 'PENDING') = (processed_at IS NULL))
);

-- At most one open request per member
CREATE UNIQUE INDEX uq_account_deletion_requests_pending ON account_deletion_requests (member_id) WHERE status = 'PENDING';
CREATE INDEX idx_account_deletion_requests_gym ON account_deletion_requests (gym_id, status, requested_at DESC);

-- 2. Anonymised members keep their row (membership payment records point to it) but no personal data.
ALTER TABLE users ADD COLUMN anonymized_at TIMESTAMPTZ;

-- 3. Gym hard delete: the gym row stays as a tombstone (status DELETED, contact details wiped) and
--    purged_at records when every tenant row was removed. A DELETED gym without purged_at is
--    finished by the next daily job.
ALTER TABLE gyms ADD COLUMN purged_at TIMESTAMPTZ;

-- 4. Notification types for deletion requests
ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'GYM_APPROVED', 'GYM_REJECTED', 'GYM_SUBSCRIPTION_EXPIRY', 'GYM_STATUS_CHANGED', 'NEW_REGISTRATION',
    'MEMBER_APPROVED', 'MEMBER_REJECTED', 'MEMBERSHIP_EXPIRY', 'MEMBERSHIP_EXPIRED', 'INACTIVITY_NUDGE',
    'LOG_REMINDER', 'ANNOUNCEMENT', 'BADGE_EARNED', 'WEEKLY_RECAP_READY',
    'ACCOUNT_DELETION_REQUESTED', 'ACCOUNT_DELETION_REJECTED'
));
