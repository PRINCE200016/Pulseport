-- V30: staff attendance and payroll summary (M7.9, feature STAFF_ATTENDANCE, D53). Staff records per
-- branch: branch admins and trainers (optionally linked) plus other staff by name, with a monthly
-- salary set by the Gym Owner. One attendance row per staff member and day: PRESENT (check-in and
-- check-out times), HALF_DAY, PAID_LEAVE or UNPAID_LEAVE. Salary due is pro-rata (D53).

CREATE TABLE staff_members (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    staff_type VARCHAR(15) NOT NULL CHECK (staff_type IN ('BRANCH_ADMIN', 'TRAINER', 'RECEPTION', 'CLEANING', 'OTHER')),
    user_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    trainer_id BIGINT REFERENCES trainers(id) ON DELETE SET NULL,
    name VARCHAR(100) NOT NULL,
    phone VARCHAR(10),
    monthly_salary NUMERIC(10,2) NOT NULL DEFAULT 0 CHECK (monthly_salary >= 0),
    weekly_off SMALLINT CHECK (weekly_off BETWEEN 1 AND 7),
    active BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_staff_members_branch ON staff_members (gym_id, branch_id);
CREATE UNIQUE INDEX uq_staff_members_user ON staff_members (user_id) WHERE user_id IS NOT NULL;
CREATE UNIQUE INDEX uq_staff_members_trainer ON staff_members (trainer_id) WHERE trainer_id IS NOT NULL;

CREATE TABLE staff_attendance (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    gym_id BIGINT NOT NULL REFERENCES gyms(id) ON DELETE CASCADE,
    branch_id BIGINT NOT NULL REFERENCES branches(id),
    staff_id BIGINT NOT NULL REFERENCES staff_members(id) ON DELETE CASCADE,
    work_date DATE NOT NULL,
    status VARCHAR(12) NOT NULL CHECK (status IN ('PRESENT', 'HALF_DAY', 'PAID_LEAVE', 'UNPAID_LEAVE')),
    check_in TIMESTAMPTZ,
    check_out TIMESTAMPTZ,
    note VARCHAR(200),
    recorded_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_staff_attendance_day UNIQUE (staff_id, work_date),
    CONSTRAINT ck_staff_attendance_times CHECK (check_out IS NULL OR (check_in IS NOT NULL AND check_out >= check_in))
);
CREATE INDEX idx_staff_attendance_gym_date ON staff_attendance (gym_id, work_date);
