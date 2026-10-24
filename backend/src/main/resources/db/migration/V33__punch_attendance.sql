-- V33: member punch in/out and attendance KPIs (M7.13, D60). Members can also punch in with a button in
-- the app (method APP; SELF stays the branch QR scan). A visit without a check-out counts as open for 180
-- minutes; the daily job closes older ones at check-in + 180 minutes.

ALTER TABLE attendance DROP CONSTRAINT ck_attendance_method;
ALTER TABLE attendance ADD CONSTRAINT ck_attendance_method CHECK (method IN ('STAFF', 'SELF', 'APP'));

-- Open visits only: "inside now" per gym or branch, and the auto check-out step
CREATE INDEX idx_attendance_open ON attendance (gym_id, branch_id, check_in_at) WHERE check_out_at IS NULL;
