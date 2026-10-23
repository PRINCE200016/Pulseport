-- V28: workout and diet plans (M7.7, feature WORKOUT_PLANS). Staff build templates once and assign
-- them to members; the assignment copies the content so later template edits do not change a
-- member's plan. One active plan of each kind per member.

CREATE TABLE plan_templates (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    kind VARCHAR(10) NOT NULL CHECK (kind IN ('WORKOUT', 'DIET')),
    name VARCHAR(80) NOT NULL,
    description VARCHAR(300),
    workout JSONB,
    diet JSONB,
    active BOOLEAN NOT NULL DEFAULT true,
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_plan_templates_content CHECK ((kind = 'WORKOUT' AND workout IS NOT NULL) OR (kind = 'DIET' AND diet IS NOT NULL))
);
CREATE INDEX idx_plan_templates_gym ON plan_templates (gym_id, kind);

CREATE TABLE member_plans (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    template_id BIGINT REFERENCES plan_templates(id) ON DELETE SET NULL,
    kind VARCHAR(10) NOT NULL CHECK (kind IN ('WORKOUT', 'DIET')),
    name VARCHAR(80) NOT NULL,
    description VARCHAR(300),
    workout JSONB,
    diet JSONB,
    start_date DATE NOT NULL,
    active BOOLEAN NOT NULL DEFAULT true,
    assigned_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_member_plans_member ON member_plans (member_id, kind);
CREATE UNIQUE INDEX uq_member_plans_active ON member_plans (member_id, kind) WHERE active;
