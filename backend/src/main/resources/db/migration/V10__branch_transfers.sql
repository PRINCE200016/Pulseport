-- V10: member branch transfer history (spec 4.7, 7.x member_branch_transfers, M5.5).
-- The member row itself (users.branch_id, member_profiles.branch_id) holds the current branch;
-- this table only records each move.

CREATE TABLE member_branch_transfers (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    from_branch_id BIGINT NOT NULL REFERENCES branches(id),
    to_branch_id BIGINT NOT NULL REFERENCES branches(id),
    reason TEXT NOT NULL,
    transferred_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    transferred_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_member_branch_transfers_branches CHECK (from_branch_id <> to_branch_id)
);

CREATE INDEX idx_member_branch_transfers_gym_at ON member_branch_transfers (gym_id, transferred_at DESC);
CREATE INDEX idx_member_branch_transfers_member ON member_branch_transfers (member_id);
