-- V24: member self check-in (M7.3, feature SELF_CHECK_IN). Every branch gets a second fixed QR token,
-- separate from the join QR, that signed-in members scan to record a visit; visits say how they were
-- recorded.

ALTER TABLE branches ADD COLUMN checkin_token VARCHAR(64);
UPDATE branches SET checkin_token = replace(gen_random_uuid()::text, '-', '') || replace(gen_random_uuid()::text, '-', '');
ALTER TABLE branches ALTER COLUMN checkin_token SET NOT NULL;
ALTER TABLE branches ADD CONSTRAINT uq_branches_checkin_token UNIQUE (checkin_token);

ALTER TABLE attendance ADD COLUMN method VARCHAR(10) NOT NULL DEFAULT 'STAFF'
    CONSTRAINT ck_attendance_method CHECK (method IN ('STAFF', 'SELF'));

