-- V11: Pulse Buddy AI (M5.3, spec 7.x ai_messages / ai_usage_daily / ai_weekly_recaps, D35).
-- Member-owned rows: tenant filter on gym_id only (D32); always queried by member_id (D4).
-- The plan flag (subscription_plans.ai_buddy_enabled, ai_daily_limit_per_member) and the member's
-- AI consent (member_profiles.ai_buddy_enabled, ai_consent_at) already exist (V2, V5).

-- 1. Chat history, kept for 30 days (daily job step OLD_BUDDY_MESSAGES_DELETED).
--    branch_id is the member's branch when the message was written (informational only).
CREATE TABLE ai_messages (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT REFERENCES branches(id) ON DELETE SET NULL,
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    sender VARCHAR(8) NOT NULL CHECK (sender IN ('MEMBER', 'BUDDY')),
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_ai_messages_member_created ON ai_messages (member_id, created_at DESC, id DESC);
CREATE INDEX idx_ai_messages_created ON ai_messages (created_at);
CREATE INDEX idx_ai_messages_gym ON ai_messages (gym_id);

-- 2. Per-member daily usage: successful provider calls (request_count) and their tokens.
--    usage_date is in the gym timezone. Incremented atomically with an upsert.
CREATE TABLE ai_usage_daily (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    usage_date DATE NOT NULL,
    request_count INT NOT NULL DEFAULT 0 CHECK (request_count >= 0),
    tokens_used INT NOT NULL DEFAULT 0 CHECK (tokens_used >= 0),
    CONSTRAINT uq_ai_usage_daily_member_date UNIQUE (member_id, usage_date)
);

-- The platform-wide daily cap sums request_count per date.
CREATE INDEX idx_ai_usage_daily_date ON ai_usage_daily (usage_date);
CREATE INDEX idx_ai_usage_daily_gym ON ai_usage_daily (gym_id);

-- 3. Weekly recaps written by the AI, generated lazily once per member and week (Monday).
--    Template fallbacks are never stored here.
CREATE TABLE ai_weekly_recaps (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    week_start DATE NOT NULL CHECK (EXTRACT(ISODOW FROM week_start) = 1),
    content TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_ai_weekly_recaps_member_week UNIQUE (member_id, week_start)
);

CREATE INDEX idx_ai_weekly_recaps_gym ON ai_weekly_recaps (gym_id);
