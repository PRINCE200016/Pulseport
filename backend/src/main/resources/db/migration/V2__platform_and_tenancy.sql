-- Flyway Migration: V2__platform_and_tenancy.sql
-- Core platform, gyms, branches, users, subscriptions, and tokens (Spec Sections 7.3 & 7.4)

-- Sequence for gym human-readable codes (GYM0001, GYM0002...)
CREATE SEQUENCE gym_code_seq START WITH 1 INCREMENT BY 1;

-- 1. platform_settings
CREATE TABLE platform_settings (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_registration_token VARCHAR(64) NOT NULL UNIQUE,
    grace_period_days INT NOT NULL DEFAULT 7,
    deletion_retention_days INT NOT NULL DEFAULT 90,
    chat_retention_days INT NOT NULL DEFAULT 30,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- Seed initial platform settings with a secure 64‑char hex token
INSERT INTO platform_settings (gym_registration_token, grace_period_days, deletion_retention_days, chat_retention_days, updated_at)
VALUES (
    replace(gen_random_uuid()::text, '-', '') || replace(gen_random_uuid()::text, '-', ''),
    7,
    90,
    30,
    NOW()
);

-- 2. subscription_plans
CREATE TABLE subscription_plans (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(80) NOT NULL,
    billing_cycle VARCHAR(10) NOT NULL CHECK (billing_cycle IN ('MONTHLY', 'YEARLY')),
    price NUMERIC(10,2) NOT NULL,
    max_branches INT NOT NULL DEFAULT 1,
    max_members INT NULL, -- NULL = unlimited
    ai_buddy_enabled BOOLEAN NOT NULL DEFAULT false,
    ai_daily_limit_per_member INT NOT NULL DEFAULT 20,
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- 3. gyms
CREATE TABLE gyms (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_code VARCHAR(12) UNIQUE,
    name VARCHAR(120) NOT NULL,
    owner_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    address VARCHAR(255),
    city VARCHAR(100),
    state VARCHAR(100),
    timezone VARCHAR(40) NOT NULL DEFAULT 'Asia/Kolkata',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (status IN (
        'PENDING', 'ACTIVE', 'GRACE', 'ON_HOLD', 'BLOCKED', 'DELETION_SCHEDULED', 'DELETED'
    )),
    rejection_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    approved_at TIMESTAMPTZ,
    blocked_at TIMESTAMPTZ,
    deletion_scheduled_at TIMESTAMPTZ,
    deleted_at TIMESTAMPTZ,
    last_branch_no INT NOT NULL DEFAULT 0,
    last_member_no INT NOT NULL DEFAULT 0
);

CREATE INDEX idx_gyms_status ON gyms (status);

-- 4. branches
CREATE TABLE branches (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_code VARCHAR(16) UNIQUE,
    name VARCHAR(120) NOT NULL,
    address VARCHAR(255),
    city VARCHAR(100),
    phone VARCHAR(20),
    status VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    member_qr_token VARCHAR(64) NOT NULL UNIQUE,
    attendance_enabled BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_branches_gym_id ON branches (gym_id);

-- 5. users
CREATE TABLE users (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT REFERENCES branches(id),
    role VARCHAR(16) NOT NULL CHECK (role IN ('PLATFORM_ADMIN', 'GYM_OWNER', 'BRANCH_ADMIN', 'MEMBER')),
    user_code VARCHAR(20) UNIQUE,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    phone VARCHAR(20),
    password_hash VARCHAR(100) NOT NULL,
    status VARCHAR(10) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'ACTIVE', 'REJECTED', 'INACTIVE')),
    must_change_password BOOLEAN NOT NULL DEFAULT false,
    approved_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    approved_at TIMESTAMPTZ,
    rejection_reason TEXT,
    ui_language VARCHAR(2) NOT NULL DEFAULT 'en' CHECK (ui_language IN ('en','hi')),
    last_login_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_user_role_context CHECK (
        (role = 'PLATFORM_ADMIN' AND gym_id IS NULL AND branch_id IS NULL) OR
        (role = 'GYM_OWNER' AND gym_id IS NOT NULL AND branch_id IS NULL) OR
        (role IN ('BRANCH_ADMIN','MEMBER') AND gym_id IS NOT NULL AND branch_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX idx_users_email_lower ON users (LOWER(email));
CREATE INDEX idx_users_gym_id ON users (gym_id);
CREATE INDEX idx_users_branch_id ON users (branch_id);
CREATE INDEX idx_users_phone ON users (phone);

-- 6. refresh_tokens
CREATE TABLE refresh_tokens (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(100) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);

-- 7. gym_subscriptions
CREATE TABLE gym_subscriptions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    plan_id BIGINT NOT NULL REFERENCES subscription_plans(id),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    grace_end_date DATE NOT NULL,
    status VARCHAR(12) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'EXPIRED', 'CANCELLED')),
    amount_paid NUMERIC(10,2),
    payment_note TEXT,
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_gym_subscriptions_gym_end_date ON gym_subscriptions (gym_id, end_date);
