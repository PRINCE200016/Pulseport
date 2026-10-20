-- V25: membership freeze (M7.4, feature FREEZE). Staff pause a member's current membership for
-- 7-90 days; the membership end date (and any later memberships) move by the frozen days. Ending a
-- freeze early gives the unused days back. History is kept per membership.

CREATE TABLE membership_freezes (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    membership_id BIGINT NOT NULL REFERENCES member_memberships(id) ON DELETE CASCADE,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    days INTEGER NOT NULL CHECK (days BETWEEN 1 AND 90),
    days_returned INTEGER NOT NULL DEFAULT 0 CHECK (days_returned >= 0),
    reason VARCHAR(200) NOT NULL,
    ended_early_on DATE,
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_membership_freezes_dates CHECK (end_date >= start_date)
);

CREATE INDEX idx_membership_freezes_member ON membership_freezes (member_id, start_date);
CREATE INDEX idx_membership_freezes_membership ON membership_freezes (membership_id);
