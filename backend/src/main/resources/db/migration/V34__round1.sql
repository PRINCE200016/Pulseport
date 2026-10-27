-- V34: Round 1 improvements (D66-D71), one migration for the whole round.

-- #5 freeze effects (D67) -------------------------------------------------------------------------
-- Which PT packages a freeze moved and how, so an early unfreeze moves exactly those back.
CREATE TABLE membership_freeze_pt_shifts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    freeze_id BIGINT NOT NULL REFERENCES membership_freezes(id) ON DELETE CASCADE,
    member_pt_package_id BIGINT NOT NULL REFERENCES member_pt_packages(id) ON DELETE CASCADE,
    start_moved BOOLEAN NOT NULL,
    days INTEGER NOT NULL CHECK (days BETWEEN 1 AND 90),
    CONSTRAINT uq_freeze_pt_shift UNIQUE (freeze_id, member_pt_package_id)
);

-- Class bookings cancelled because a freeze started tell the member
ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'GYM_APPROVED', 'GYM_REJECTED', 'GYM_SUBSCRIPTION_EXPIRY', 'GYM_STATUS_CHANGED', 'NEW_REGISTRATION',
    'MEMBER_APPROVED', 'MEMBER_REJECTED', 'MEMBERSHIP_EXPIRY', 'MEMBERSHIP_EXPIRED', 'INACTIVITY_NUDGE',
    'LOG_REMINDER', 'ANNOUNCEMENT', 'BADGE_EARNED', 'WEEKLY_RECAP_READY',
    'ACCOUNT_DELETION_REQUESTED', 'ACCOUNT_DELETION_REJECTED', 'CLASS_SPOT_CONFIRMED', 'REFERRAL_REWARD',
    'CLASS_BOOKING_CANCELLED'
));

-- Round 1 #2 (D69): punch-in geofence per branch, off by default. Uses the D52 branch coordinates; a
-- branch without them has no geofence. The member's location is checked at punch time and never stored.
ALTER TABLE branches
    ADD COLUMN geofence_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN geofence_radius_m INTEGER NOT NULL DEFAULT 200,
    ADD CONSTRAINT chk_branches_geofence_radius CHECK (geofence_radius_m BETWEEN 50 AND 1000);
