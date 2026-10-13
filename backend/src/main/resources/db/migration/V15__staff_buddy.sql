-- V15: Staff Pulsy (M6.5, D38). Pulsy for the Platform Admin, Gym Owners and Branch Admins.
-- Staff rows are owned by the user: gym_id is NULL for the Platform Admin, so these tables are not
-- tenant-filtered by gym and are always queried by user_id (from the JWT).

-- 1. One-time consent that Google processes the staff member's questions (D17, D35).
CREATE TABLE staff_ai_consents (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    consented_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 2. Chat history, kept for the same retention as member chats (daily job OLD_BUDDY_MESSAGES_DELETED).
CREATE TABLE staff_ai_messages (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    gym_id BIGINT REFERENCES gyms(id) ON DELETE CASCADE,
    sender VARCHAR(8) NOT NULL CHECK (sender IN ('STAFF', 'BUDDY')),
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_staff_ai_messages_user_created ON staff_ai_messages (user_id, created_at DESC, id DESC);
CREATE INDEX idx_staff_ai_messages_created ON staff_ai_messages (created_at);
CREATE INDEX idx_staff_ai_messages_gym ON staff_ai_messages (gym_id);

-- 3. Successful AI calls per staff user and day (India date). Counted in the platform daily cap too.
CREATE TABLE staff_ai_usage_daily (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    gym_id BIGINT REFERENCES gyms(id) ON DELETE CASCADE,
    usage_date DATE NOT NULL,
    request_count INT NOT NULL DEFAULT 0 CHECK (request_count >= 0),
    tokens_used INT NOT NULL DEFAULT 0 CHECK (tokens_used >= 0),
    CONSTRAINT uq_staff_ai_usage_daily_user_date UNIQUE (user_id, usage_date)
);

CREATE INDEX idx_staff_ai_usage_daily_date ON staff_ai_usage_daily (usage_date);
