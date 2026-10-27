-- V35: Round 2 (D76-D80), one migration for all items.

-- D76: visits of a trial pass holder (an enquiry, not a member). One a day; the reminder after the
-- trial ends is a notification of the new type TRIAL_ENDED.
CREATE TABLE trial_visits (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    enquiry_id BIGINT NOT NULL REFERENCES enquiries(id) ON DELETE CASCADE,
    visit_date DATE NOT NULL,
    check_in_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_trial_visits_day UNIQUE (enquiry_id, visit_date)
);
CREATE INDEX idx_trial_visits_branch_day ON trial_visits (gym_id, branch_id, visit_date);

ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'GYM_APPROVED', 'GYM_REJECTED', 'GYM_SUBSCRIPTION_EXPIRY', 'GYM_STATUS_CHANGED', 'NEW_REGISTRATION',
    'MEMBER_APPROVED', 'MEMBER_REJECTED', 'MEMBERSHIP_EXPIRY', 'MEMBERSHIP_EXPIRED', 'INACTIVITY_NUDGE',
    'LOG_REMINDER', 'ANNOUNCEMENT', 'BADGE_EARNED', 'WEEKLY_RECAP_READY',
    'ACCOUNT_DELETION_REQUESTED', 'ACCOUNT_DELETION_REJECTED', 'CLASS_SPOT_CONFIRMED', 'REFERRAL_REWARD',
    'CLASS_BOOKING_CANCELLED', 'TRIAL_ENDED', 'ENQUIRY_ONLINE'
));

-- D77: the not-coming KPI list as a WhatsApp list; a nudge is recorded once per member per day.
ALTER TABLE whatsapp_templates DROP CONSTRAINT chk_whatsapp_templates_kind;
ALTER TABLE whatsapp_templates ADD CONSTRAINT chk_whatsapp_templates_kind
    CHECK (kind IN ('RENEWAL_DUE', 'EXPIRED', 'BIRTHDAY', 'INACTIVE', 'FOLLOW_UP', 'NOT_COMING'));
ALTER TABLE whatsapp_sends DROP CONSTRAINT chk_whatsapp_sends_kind;
ALTER TABLE whatsapp_sends ADD CONSTRAINT chk_whatsapp_sends_kind
    CHECK (kind IN ('RENEWAL_DUE', 'EXPIRED', 'BIRTHDAY', 'INACTIVE', 'FOLLOW_UP', 'NOT_COMING'));

-- D78: the member ticks today's workout of their assigned plan as done; one a day, undo the same day.
CREATE TABLE workout_completions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    member_plan_id BIGINT NOT NULL REFERENCES member_plans(id) ON DELETE CASCADE,
    done_date DATE NOT NULL,
    day_index SMALLINT NOT NULL CHECK (day_index BETWEEN 0 AND 13),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_workout_completions_day UNIQUE (member_id, done_date)
);
CREATE INDEX idx_workout_completions_plan ON workout_completions (member_plan_id, done_date);
