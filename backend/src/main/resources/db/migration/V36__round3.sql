-- V36: Round 3 (D83-D85), one migration for all items.

-- D83: expenses the Gym Owner records, per branch or gym-wide (branch_id NULL), for the profit view.
CREATE TABLE expenses (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT REFERENCES branches(id),
    expense_date DATE NOT NULL,
    category VARCHAR(15) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    note VARCHAR(300),
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_expenses_category CHECK (category IN ('RENT', 'SALARY', 'ELECTRICITY', 'EQUIPMENT', 'MAINTENANCE', 'MARKETING', 'OTHER')),
    CONSTRAINT chk_expenses_amount CHECK (amount > 0)
);
CREATE INDEX idx_expenses_gym_date ON expenses (gym_id, expense_date);

-- D84: the monthly report email to the owner; on by default, sent at most once per gym and month.
ALTER TABLE gyms ADD COLUMN monthly_report_enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE gyms ADD COLUMN monthly_report_sent_for VARCHAR(7);

-- D85: push devices of a user: WEB (Web Push endpoint + keys) or FCM (Android registration token).
-- No gym_id: rows go with their user (like refresh tokens).
CREATE TABLE push_subscriptions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    kind VARCHAR(5) NOT NULL,
    token VARCHAR(1000) NOT NULL,
    p256dh VARCHAR(200),
    auth VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_push_subscriptions_kind CHECK (kind IN ('WEB', 'FCM')),
    CONSTRAINT chk_push_subscriptions_web_keys CHECK (kind <> 'WEB' OR (p256dh IS NOT NULL AND auth IS NOT NULL)),
    CONSTRAINT uq_push_subscriptions_token UNIQUE (kind, token)
);
CREATE INDEX idx_push_subscriptions_user ON push_subscriptions (user_id);

-- D85: a workout or diet plan assigned to a member is now an in-app notification (and a push).
ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'GYM_APPROVED', 'GYM_REJECTED', 'GYM_SUBSCRIPTION_EXPIRY', 'GYM_STATUS_CHANGED', 'NEW_REGISTRATION',
    'MEMBER_APPROVED', 'MEMBER_REJECTED', 'MEMBERSHIP_EXPIRY', 'MEMBERSHIP_EXPIRED', 'INACTIVITY_NUDGE',
    'LOG_REMINDER', 'ANNOUNCEMENT', 'BADGE_EARNED', 'WEEKLY_RECAP_READY',
    'ACCOUNT_DELETION_REQUESTED', 'ACCOUNT_DELETION_REJECTED', 'CLASS_SPOT_CONFIRMED', 'REFERRAL_REWARD',
    'CLASS_BOOKING_CANCELLED', 'TRIAL_ENDED', 'ENQUIRY_ONLINE', 'PLAN_ASSIGNED'
));
