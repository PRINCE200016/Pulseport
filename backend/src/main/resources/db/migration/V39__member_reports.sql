-- V39: Pulsy's weekly and monthly member reports (D97). One row per member and period, made by the
-- daily job: the period's numbers (stats, JSON), the text (content, JSON: went well, mistakes, what to
-- fix and three actions) written by the AI or by rules, and the state of its email.
CREATE TABLE member_reports (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    period VARCHAR(5) NOT NULL,
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    language VARCHAR(2) NOT NULL,
    source VARCHAR(5) NOT NULL,
    stats TEXT NOT NULL,
    content TEXT NOT NULL,
    email_status VARCHAR(8) NOT NULL DEFAULT 'PENDING',
    emailed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_member_reports_period UNIQUE (member_id, period, period_start),
    CONSTRAINT chk_member_reports_period CHECK (period IN ('WEEK', 'MONTH')),
    CONSTRAINT chk_member_reports_language CHECK (language IN ('en', 'hi')),
    CONSTRAINT chk_member_reports_source CHECK (source IN ('AI', 'RULES')),
    CONSTRAINT chk_member_reports_email CHECK (email_status IN ('PENDING', 'SENT', 'SKIPPED', 'FAILED')),
    CONSTRAINT chk_member_reports_dates CHECK (period_end >= period_start)
);
CREATE INDEX idx_member_reports_gym_created ON member_reports (gym_id, created_at);
CREATE INDEX idx_member_reports_email ON member_reports (email_status, created_at);

-- D97: the member gets each report by email unless they turn it off.
ALTER TABLE member_profiles ADD COLUMN report_email_enabled BOOLEAN NOT NULL DEFAULT TRUE;

-- D97: a report being ready is an in-app notification (and a push).
ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'GYM_APPROVED', 'GYM_REJECTED', 'GYM_SUBSCRIPTION_EXPIRY', 'GYM_STATUS_CHANGED', 'NEW_REGISTRATION',
    'MEMBER_APPROVED', 'MEMBER_REJECTED', 'MEMBERSHIP_EXPIRY', 'MEMBERSHIP_EXPIRED', 'INACTIVITY_NUDGE',
    'LOG_REMINDER', 'ANNOUNCEMENT', 'BADGE_EARNED', 'WEEKLY_RECAP_READY',
    'ACCOUNT_DELETION_REQUESTED', 'ACCOUNT_DELETION_REJECTED', 'CLASS_SPOT_CONFIRMED', 'REFERRAL_REWARD',
    'CLASS_BOOKING_CANCELLED', 'TRIAL_ENDED', 'ENQUIRY_ONLINE', 'PLAN_ASSIGNED', 'REPORT_READY'
));
