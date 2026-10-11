-- V7: in-app notifications (spec 7.x, Appendix C, M4.1). The (user_id, ref_key) unique key makes
-- every notification, and the email that goes with it, happen at most once.

CREATE TABLE notifications (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT REFERENCES branches(id) ON DELETE SET NULL,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL CHECK (type IN (
        'GYM_APPROVED', 'GYM_REJECTED', 'GYM_SUBSCRIPTION_EXPIRY', 'GYM_STATUS_CHANGED', 'NEW_REGISTRATION',
        'MEMBER_APPROVED', 'MEMBER_REJECTED', 'MEMBERSHIP_EXPIRY', 'MEMBERSHIP_EXPIRED', 'INACTIVITY_NUDGE',
        'LOG_REMINDER', 'ANNOUNCEMENT', 'BADGE_EARNED', 'WEEKLY_RECAP_READY'
    )),
    title VARCHAR(120) NOT NULL,
    message TEXT NOT NULL,
    -- Deduplication key, e.g. MEMBERSHIP_EXPIRY:551:7
    ref_key VARCHAR(100) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT false,
    read_at TIMESTAMPTZ,
    sent_via VARCHAR(8) NOT NULL DEFAULT 'IN_APP' CHECK (sent_via IN ('IN_APP', 'EMAIL', 'BOTH')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notifications_user_ref UNIQUE (user_id, ref_key)
);

CREATE INDEX idx_notifications_user_read ON notifications (user_id, is_read, created_at DESC);
