-- V27: classes and slot booking (M7.6, feature CLASSES). A weekly schedule per branch (day of week,
-- start time, duration, capacity, optional trainer); members book a dated occurrence up to 7 days
-- ahead; a full class has a waitlist promoted in booking order when someone cancels.

CREATE TABLE gym_classes (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    name VARCHAR(80) NOT NULL,
    trainer_id BIGINT REFERENCES trainers(id) ON DELETE SET NULL,
    day_of_week INTEGER NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    start_time TIME NOT NULL,
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes BETWEEN 15 AND 240),
    capacity INTEGER NOT NULL CHECK (capacity BETWEEN 1 AND 200),
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_gym_classes_branch ON gym_classes (gym_id, branch_id, day_of_week);

CREATE TABLE class_bookings (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    class_id BIGINT NOT NULL REFERENCES gym_classes(id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    class_date DATE NOT NULL,
    status VARCHAR(12) NOT NULL CHECK (status IN ('BOOKED', 'WAITLISTED', 'CANCELLED', 'ATTENDED', 'NO_SHOW')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    cancelled_at TIMESTAMPTZ
);
CREATE INDEX idx_class_bookings_class_date ON class_bookings (class_id, class_date, created_at);
CREATE INDEX idx_class_bookings_member ON class_bookings (member_id, class_date);
-- One live booking per member and occurrence
CREATE UNIQUE INDEX uq_class_bookings_live ON class_bookings (class_id, class_date, member_id) WHERE status <> 'CANCELLED';

ALTER TABLE notifications DROP CONSTRAINT notifications_type_check;
ALTER TABLE notifications ADD CONSTRAINT notifications_type_check CHECK (type IN (
    'GYM_APPROVED', 'GYM_REJECTED', 'GYM_SUBSCRIPTION_EXPIRY', 'GYM_STATUS_CHANGED', 'NEW_REGISTRATION',
    'MEMBER_APPROVED', 'MEMBER_REJECTED', 'MEMBERSHIP_EXPIRY', 'MEMBERSHIP_EXPIRED', 'INACTIVITY_NUDGE',
    'LOG_REMINDER', 'ANNOUNCEMENT', 'BADGE_EARNED', 'WEEKLY_RECAP_READY',
    'ACCOUNT_DELETION_REQUESTED', 'ACCOUNT_DELETION_REJECTED', 'CLASS_SPOT_CONFIRMED'
));
