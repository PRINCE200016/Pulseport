-- V8: member badges (spec 7.x member_badges, Appendix B, M5.1). Streaks live in
-- member_profiles.current_streak / longest_streak (V5). A badge is earned once per member.

CREATE TABLE member_badges (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    badge_code VARCHAR(30) NOT NULL CHECK (badge_code IN (
        'FIRST_LOG', 'STREAK_3', 'STREAK_7', 'STREAK_30', 'STEPS_10K', 'SLEEP_CHAMP_7', 'WORKOUT_20', 'COMEBACK'
    )),
    earned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_member_badges_member_code UNIQUE (member_id, badge_code)
);

CREATE INDEX idx_member_badges_gym ON member_badges (gym_id);
