-- V6: health tracking (spec 7.6, M3.1). Member-owned rows keep gym_id and the branch at the time
-- of logging; Branch Admin access goes through the member's current branch (D5).

-- 1. workout_types: platform-wide master list with MET values (spec Appendix A).
CREATE TABLE workout_types (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(60) NOT NULL,
    met_value NUMERIC(4,1) NOT NULL CHECK (met_value > 0 AND met_value <= 25),
    is_active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_workout_types_name ON workout_types (LOWER(name));

INSERT INTO workout_types (name, met_value) VALUES
    ('Walking (moderate)', 3.5),
    ('Brisk walking', 4.3),
    ('Running (8 km/h)', 8.3),
    ('Treadmill jogging', 7.0),
    ('Weight training (general)', 5.0),
    ('Weight training (vigorous)', 6.0),
    ('Circuit training / HIIT', 8.0),
    ('Cardio machines (elliptical)', 5.0),
    ('Rowing machine (moderate)', 7.0),
    ('CrossFit style', 8.0),
    ('Cycling (moderate)', 6.8),
    ('Stationary bike (moderate)', 6.8),
    ('Swimming (moderate)', 5.8),
    ('Yoga', 2.5),
    ('Pilates', 3.0),
    ('Zumba / aerobic dance', 6.5),
    ('Stretching', 2.3),
    ('Skipping rope', 11.8),
    ('Sports (badminton)', 5.5),
    ('Other', 4.0);

-- 2. daily_health_logs: one row per member per day.
CREATE TABLE daily_health_logs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    log_date DATE NOT NULL,
    steps INT CHECK (steps BETWEEN 0 AND 100000),
    sleep_start TIMESTAMPTZ,
    sleep_end TIMESTAMPTZ,
    sleep_minutes INT CHECK (sleep_minutes BETWEEN 0 AND 1440),
    water_glasses SMALLINT CHECK (water_glasses BETWEEN 0 AND 30),
    -- System-calculated: stored workout calories + step calories (spec 8.4)
    total_calories_burned INT NOT NULL DEFAULT 0,
    source VARCHAR(12) NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'BUDDY', 'MOBILE_APP', 'WEARABLE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ,
    CONSTRAINT uq_daily_health_logs_member_date UNIQUE (member_id, log_date),
    CONSTRAINT chk_daily_health_logs_sleep CHECK (sleep_start IS NULL OR sleep_end IS NULL OR sleep_end > sleep_start)
);

CREATE INDEX idx_daily_health_logs_gym_date ON daily_health_logs (gym_id, log_date);

-- 3. workout_logs: several per day allowed; calories calculated and stored at save time.
CREATE TABLE workout_logs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    log_date DATE NOT NULL,
    workout_type_id BIGINT NOT NULL REFERENCES workout_types(id),
    duration_minutes SMALLINT NOT NULL CHECK (duration_minutes BETWEEN 1 AND 600),
    calories_burned INT NOT NULL CHECK (calories_burned >= 0),
    source VARCHAR(12) NOT NULL DEFAULT 'MANUAL' CHECK (source IN ('MANUAL', 'BUDDY')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ
);

CREATE INDEX idx_workout_logs_member_date ON workout_logs (member_id, log_date);
CREATE INDEX idx_workout_logs_gym_date ON workout_logs (gym_id, log_date);

-- 4. weight_logs: one weight per member per day.
CREATE TABLE weight_logs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    member_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    log_date DATE NOT NULL,
    weight_kg NUMERIC(5,1) NOT NULL CHECK (weight_kg BETWEEN 20 AND 300),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ,
    CONSTRAINT uq_weight_logs_member_date UNIQUE (member_id, log_date)
);

CREATE INDEX idx_weight_logs_member_date ON weight_logs (member_id, log_date);
