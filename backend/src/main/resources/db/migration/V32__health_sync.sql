-- V32: automatic health sync from the Android app (M7.12, D49, D55). Phone values (source
-- MOBILE_APP) fill a value only where the member has not typed one; typed values stay MANUAL.

ALTER TABLE daily_health_logs
    ADD COLUMN steps_source VARCHAR(12) CONSTRAINT chk_daily_health_logs_steps_source CHECK (steps_source IN ('MANUAL', 'MOBILE_APP')),
    ADD COLUMN sleep_source VARCHAR(12) CONSTRAINT chk_daily_health_logs_sleep_source CHECK (sleep_source IN ('MANUAL', 'MOBILE_APP')),
    -- Shown to the member; not part of the calculated calories (D13)
    ADD COLUMN resting_heart_rate SMALLINT CONSTRAINT chk_daily_health_logs_rhr CHECK (resting_heart_rate BETWEEN 20 AND 250),
    ADD COLUMN active_calories INT CONSTRAINT chk_daily_health_logs_active_kcal CHECK (active_calories BETWEEN 0 AND 20000);

-- Existing values were typed by the member
UPDATE daily_health_logs SET steps_source = 'MANUAL' WHERE steps IS NOT NULL;
UPDATE daily_health_logs SET sleep_source = 'MANUAL' WHERE sleep_minutes IS NOT NULL;

ALTER TABLE weight_logs ADD COLUMN source VARCHAR(12) NOT NULL DEFAULT 'MANUAL'
    CONSTRAINT chk_weight_logs_source CHECK (source IN ('MANUAL', 'MOBILE_APP'));

-- Exercise sessions from the phone become workouts; the Health Connect record id makes them idempotent
ALTER TABLE workout_logs DROP CONSTRAINT workout_logs_source_check;
ALTER TABLE workout_logs ADD CONSTRAINT workout_logs_source_check CHECK (source IN ('MANUAL', 'BUDDY', 'MOBILE_APP'));
ALTER TABLE workout_logs ADD COLUMN external_id VARCHAR(100);
CREATE UNIQUE INDEX uq_workout_logs_member_external ON workout_logs (member_id, external_id) WHERE external_id IS NOT NULL;

-- A phone allowed to sync in the background. Only a hash of the token is stored; turning sync off
-- revokes it. One active device per member.
CREATE TABLE health_sync_devices (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id        BIGINT       NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    member_id     BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash    VARCHAR(64)  NOT NULL UNIQUE,
    device_name   VARCHAR(80),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    last_sync_at  TIMESTAMPTZ,
    revoked_at    TIMESTAMPTZ
);
CREATE INDEX idx_health_sync_devices_member ON health_sync_devices (member_id) WHERE revoked_at IS NULL;
