-- V19: plan descriptions and benefits (D47). PulsePort subscription plans (what a gym gets) and gym
-- membership plans (what a member gets) can each carry a short description and up to 12 benefit
-- lines, e.g. ["Locker", "Steam and sauna", "2 personal training sessions a month"]. Text only; the
-- limits (branches, members, AI) stay in their own columns.

ALTER TABLE subscription_plans
    ADD COLUMN description VARCHAR(200),
    ADD COLUMN benefits JSONB NOT NULL DEFAULT '[]'::jsonb
        CONSTRAINT ck_subscription_plans_benefits CHECK (jsonb_typeof(benefits) = 'array' AND jsonb_array_length(benefits) <= 12);

ALTER TABLE membership_plans
    ADD COLUMN description VARCHAR(200),
    ADD COLUMN benefits JSONB NOT NULL DEFAULT '[]'::jsonb
        CONSTRAINT ck_membership_plans_benefits CHECK (jsonb_typeof(benefits) = 'array' AND jsonb_array_length(benefits) <= 12);
