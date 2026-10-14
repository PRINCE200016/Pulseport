-- V17: referral tracking (add-on W2, D43). A gym registered through another gym's PulsePort link or
-- code records which gym referred it. Tracking only: no rewards or payouts.
ALTER TABLE gyms ADD COLUMN referred_by_gym_id BIGINT REFERENCES gyms(id) ON DELETE SET NULL;
CREATE INDEX idx_gyms_referred_by ON gyms (referred_by_gym_id) WHERE referred_by_gym_id IS NOT NULL;
