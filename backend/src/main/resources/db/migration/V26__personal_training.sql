-- V26: trainers and personal training packages (M7.5, feature PERSONAL_TRAINING). Trainers have no
-- login; packages are sold to members like memberships (amount recorded, payment collected at the
-- gym); each session is logged against the member's package. Commission is a percentage of the
-- package amounts sold with the trainer.

CREATE TABLE trainers (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    name VARCHAR(100) NOT NULL,
    phone VARCHAR(10),
    speciality VARCHAR(100),
    commission_percent NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (commission_percent BETWEEN 0 AND 100),
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_trainers_branch ON trainers (gym_id, branch_id);

CREATE TABLE pt_packages (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    name VARCHAR(80) NOT NULL,
    sessions INTEGER NOT NULL CHECK (sessions BETWEEN 1 AND 200),
    validity_days INTEGER NOT NULL CHECK (validity_days BETWEEN 1 AND 365),
    price NUMERIC(10,2) NOT NULL CHECK (price >= 0),
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_pt_packages_gym ON pt_packages (gym_id);

CREATE TABLE member_pt_packages (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    package_id BIGINT NOT NULL REFERENCES pt_packages(id),
    trainer_id BIGINT REFERENCES trainers(id) ON DELETE SET NULL,
    package_name VARCHAR(80) NOT NULL,
    sessions_total INTEGER NOT NULL CHECK (sessions_total >= 1),
    sessions_used INTEGER NOT NULL DEFAULT 0 CHECK (sessions_used >= 0),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    amount NUMERIC(10,2) CHECK (amount >= 0),
    status VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'COMPLETED', 'CANCELLED')),
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_member_pt_packages_used CHECK (sessions_used <= sessions_total),
    CONSTRAINT ck_member_pt_packages_dates CHECK (end_date >= start_date)
);
CREATE INDEX idx_member_pt_packages_member ON member_pt_packages (member_id, start_date);
CREATE INDEX idx_member_pt_packages_gym_created ON member_pt_packages (gym_id, created_at);

CREATE TABLE pt_sessions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_package_id BIGINT NOT NULL REFERENCES member_pt_packages(id) ON DELETE CASCADE,
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    trainer_id BIGINT REFERENCES trainers(id) ON DELETE SET NULL,
    session_date DATE NOT NULL,
    note VARCHAR(200),
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_pt_sessions_gym_date ON pt_sessions (gym_id, session_date);
CREATE INDEX idx_pt_sessions_package ON pt_sessions (member_package_id);
