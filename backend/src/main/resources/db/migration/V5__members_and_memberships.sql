-- V5: member data model (spec 7.4, 7.5) and single-use set-password links (M2.2).

-- 1. membership_plans: plans a gym sells to its members. Fees are collected offline; price is informational.
CREATE TABLE membership_plans (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT REFERENCES branches(id) ON DELETE CASCADE,
    access_type VARCHAR(14) NOT NULL CHECK (access_type IN ('SINGLE_BRANCH', 'ALL_BRANCHES')),
    name VARCHAR(80) NOT NULL,
    duration_days INT NOT NULL CHECK (duration_days BETWEEN 1 AND 3660),
    price NUMERIC(10,2) NOT NULL CHECK (price >= 0),
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ,
    -- BR-10: a SINGLE_BRANCH plan belongs to one branch; an ALL_BRANCHES plan to none
    CONSTRAINT chk_membership_plan_branch CHECK (
        (access_type = 'SINGLE_BRANCH' AND branch_id IS NOT NULL) OR
        (access_type = 'ALL_BRANCHES' AND branch_id IS NULL)
    )
);

CREATE INDEX idx_membership_plans_gym ON membership_plans (gym_id);
CREATE INDEX idx_membership_plans_branch ON membership_plans (branch_id);
-- Plan names are unique within the same scope (one branch, or the whole gym)
CREATE UNIQUE INDEX uq_membership_plans_scope_name ON membership_plans (gym_id, COALESCE(branch_id, 0), LOWER(name));

-- 2. member_profiles: one row per member (users.role = MEMBER).
CREATE TABLE member_profiles (
    user_id BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    gender VARCHAR(10) CHECK (gender IN ('MALE', 'FEMALE', 'OTHER')),
    date_of_birth DATE,
    height_cm NUMERIC(5,1) CHECK (height_cm BETWEEN 50 AND 260),
    fitness_goal VARCHAR(16) CHECK (fitness_goal IN ('WEIGHT_LOSS', 'MUSCLE_GAIN', 'FITNESS')),
    step_goal INT NOT NULL DEFAULT 8000 CHECK (step_goal BETWEEN 1000 AND 100000),
    sleep_goal_minutes INT NOT NULL DEFAULT 450 CHECK (sleep_goal_minutes BETWEEN 180 AND 720),
    water_goal INT NOT NULL DEFAULT 8 CHECK (water_goal BETWEEN 1 AND 30),
    current_streak INT NOT NULL DEFAULT 0,
    longest_streak INT NOT NULL DEFAULT 0,
    emergency_contact VARCHAR(15),
    -- D17: health logging requires this consent
    health_data_consent BOOLEAN NOT NULL DEFAULT false,
    consent_at TIMESTAMPTZ,
    -- Separate consent for Pulse Buddy (AI)
    ai_buddy_enabled BOOLEAN NOT NULL DEFAULT false,
    ai_consent_at TIMESTAMPTZ,
    buddy_name VARCHAR(30) NOT NULL DEFAULT 'Buddy',
    buddy_language VARCHAR(12) NOT NULL DEFAULT 'HINGLISH' CHECK (buddy_language IN ('HINGLISH', 'HINDI', 'ENGLISH')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);

CREATE INDEX idx_member_profiles_gym_branch ON member_profiles (gym_id, branch_id);

-- 3. member_memberships: membership periods of a member (history), paid offline.
CREATE TABLE member_memberships (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    plan_id BIGINT NOT NULL REFERENCES membership_plans(id),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'EXPIRED', 'CANCELLED')),
    amount NUMERIC(10,2) CHECK (amount >= 0),
    notes TEXT,
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    cancelled_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    cancelled_at TIMESTAMPTZ,
    cancel_reason TEXT,
    CONSTRAINT chk_member_membership_dates CHECK (end_date >= start_date)
);

CREATE INDEX idx_member_memberships_gym_end ON member_memberships (gym_id, end_date);
CREATE INDEX idx_member_memberships_member ON member_memberships (member_id, start_date);
CREATE INDEX idx_member_memberships_branch_end ON member_memberships (branch_id, end_date);

-- 4. set_password_tokens: single-use links for accounts created without a password (bulk-imported
--    members, staff). Only a SHA-256 hash of the token is stored.
CREATE TABLE set_password_tokens (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_set_password_tokens_user ON set_password_tokens (user_id);
