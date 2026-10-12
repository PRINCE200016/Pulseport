-- V9: retention features (M5.4): announcements and optional attendance (spec 7.6, 7.7).

-- 1. announcements: from one branch, or from the Gym Owner to all branches (branch_id NULL).
--    Every announcement expires; the daily job purges those expired for more than 30 days.
CREATE TABLE announcements (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT REFERENCES branches(id) ON DELETE CASCADE,
    title VARCHAR(120) NOT NULL,
    message TEXT NOT NULL,
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_announcements_expiry CHECK (expires_at > created_at)
);

CREATE INDEX idx_announcements_gym_created ON announcements (gym_id, created_at DESC);
CREATE INDEX idx_announcements_branch ON announcements (branch_id);
CREATE INDEX idx_announcements_expires ON announcements (expires_at);

-- 2. attendance: used only while the branch has attendance_enabled; branch_id is where the
--    member checked in.
CREATE TABLE attendance (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    check_in_at TIMESTAMPTZ NOT NULL,
    check_out_at TIMESTAMPTZ,
    recorded_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_attendance_check_out CHECK (check_out_at IS NULL OR check_out_at >= check_in_at)
);

CREATE INDEX idx_attendance_gym_branch_check_in ON attendance (gym_id, branch_id, check_in_at);
CREATE INDEX idx_attendance_member_check_in ON attendance (member_id, check_in_at DESC);
