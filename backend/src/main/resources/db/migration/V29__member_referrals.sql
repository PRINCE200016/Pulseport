-- V29: member referral rewards (M7.8). A member shares their code; when the friend they referred is
-- approved, the referrer earns the gym's reward: bonus days on their current or next membership.

-- 0 = rewards off (the default: the owner decides to give days away)
ALTER TABLE gyms ADD COLUMN referral_reward_days INTEGER NOT NULL DEFAULT 0
    CONSTRAINT gyms_referral_reward_days_check CHECK (referral_reward_days BETWEEN 0 AND 60);

-- Created on first use; unique across the platform so a code alone finds the member
ALTER TABLE users ADD COLUMN referral_code VARCHAR(12);
CREATE UNIQUE INDEX uq_users_referral_code ON users (referral_code) WHERE referral_code IS NOT NULL;

CREATE TABLE member_referrals (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id          BIGINT       NOT NULL REFERENCES gyms(id),
    -- the referred member's branch (branch admins see referrals into their branch)
    branch_id       BIGINT       NOT NULL REFERENCES branches(id),
    referrer_id     BIGINT       NOT NULL REFERENCES users(id),
    referred_id     BIGINT       NOT NULL UNIQUE REFERENCES users(id),
    -- PENDING: friend not approved yet; EARNED: approved, waiting for the referrer's next membership;
    -- REWARDED: days added; NO_REWARD: approved while rewards were off
    status          VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    reward_days     INTEGER,
    membership_id   BIGINT REFERENCES member_memberships(id),
    rewarded_at     TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT member_referrals_status_check CHECK (status IN ('PENDING', 'EARNED', 'REWARDED', 'NO_REWARD')),
    CONSTRAINT member_referrals_not_self CHECK (referrer_id <> referred_id)
);
CREATE INDEX idx_member_referrals_referrer ON member_referrals (referrer_id, created_at DESC);
CREATE INDEX idx_member_referrals_gym ON member_referrals (gym_id, created_at DESC);

ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'GYM_APPROVED', 'GYM_REJECTED', 'GYM_SUBSCRIPTION_EXPIRY', 'GYM_STATUS_CHANGED', 'NEW_REGISTRATION',
    'MEMBER_APPROVED', 'MEMBER_REJECTED', 'MEMBERSHIP_EXPIRY', 'MEMBERSHIP_EXPIRED', 'INACTIVITY_NUDGE',
    'LOG_REMINDER', 'ANNOUNCEMENT', 'BADGE_EARNED', 'WEEKLY_RECAP_READY',
    'ACCOUNT_DELETION_REQUESTED', 'ACCOUNT_DELETION_REJECTED', 'CLASS_SPOT_CONFIRMED', 'REFERRAL_REWARD'
));
