-- Realistic load for the M6.4 slow-query and storage review (MASTER_PLAN M6.4: 10 gyms x 3000 members x 90 days).
-- Run ONLY against a throwaway database whose name contains "perf", after the backend has migrated it once:
--   psql -d pulseport_perf -f scripts/perf-seed.sql
-- Every account uses the demo password Demo@Pulse2026. Deterministic (setseed), about 3.3 million rows, a few minutes.
\set ON_ERROR_STOP on

DO $$
BEGIN
    IF current_database() NOT LIKE '%perf%' THEN
        RAISE EXCEPTION 'perf-seed.sql runs only on a database whose name contains "perf" (this is %)', current_database();
    END IF;
    IF EXISTS (SELECT 1 FROM gyms WHERE gym_code LIKE 'PRF%') THEN
        RAISE EXCEPTION 'Perf data is already present';
    END IF;
END $$;

CREATE EXTENSION IF NOT EXISTS pgcrypto;
SELECT setseed(0.42);

CREATE TEMP TABLE perf_params AS
SELECT crypt('Demo@Pulse2026', gen_salt('bf', 10)) AS pw,
       (now() AT TIME ZONE 'Asia/Kolkata')::date AS today;

-- Platform plan with room for 3 branches and 3000 members, AI on
INSERT INTO subscription_plans (name, billing_cycle, price, max_branches, max_members, ai_buddy_enabled, ai_daily_limit_per_member)
VALUES ('Perf Pro', 'YEARLY', 24000, 5, 5000, true, 20);

-- 10 gyms, 3 branches each (attendance on in the first branch of every gym)
INSERT INTO gyms (gym_code, name, owner_name, email, phone, city, state, status, approved_at, last_branch_no, last_member_no, created_at)
SELECT 'PRF' || lpad(g::text, 4, '0'), 'Perf Gym ' || g, 'Perf Owner ' || g, 'perf.gym' || g || '@perf.test', '98000' || lpad(g::text, 5, '0'),
       (ARRAY['Pune', 'Mumbai', 'Bengaluru', 'Delhi', 'Jaipur'])[1 + g % 5], 'Maharashtra', 'ACTIVE', now() - interval '400 days', 3, 3000,
       now() - interval '400 days'
FROM generate_series(1, 10) g;

INSERT INTO branches (gym_id, branch_code, name, city, status, member_qr_token, attendance_enabled, created_at)
SELECT gy.id, gy.gym_code || '-B0' || b, 'Branch ' || b, gy.city, 'ACTIVE', encode(gen_random_bytes(32), 'hex'), b = 1, gy.created_at
FROM gyms gy CROSS JOIN generate_series(1, 3) b
WHERE gy.gym_code LIKE 'PRF%';

INSERT INTO gym_subscriptions (gym_id, plan_id, start_date, end_date, grace_end_date, status, amount_paid, created_at)
SELECT gy.id, (SELECT id FROM subscription_plans WHERE name = 'Perf Pro'), p.today - 200, p.today + 165, p.today + 172, 'ACTIVE', 24000,
       now() - interval '200 days'
FROM gyms gy, perf_params p WHERE gy.gym_code LIKE 'PRF%';

-- Staff: one owner per gym (perf.owner<g>@perf.test), one branch admin per branch (perf.admin<g>.<b>@perf.test)
INSERT INTO users (gym_id, role, full_name, email, phone, password_hash, status, approved_at, created_at)
SELECT gy.id, 'GYM_OWNER', gy.owner_name, 'perf.owner' || substr(gy.gym_code, 4)::int || '@perf.test', gy.phone, p.pw, 'ACTIVE', gy.approved_at, gy.created_at
FROM gyms gy, perf_params p WHERE gy.gym_code LIKE 'PRF%';

INSERT INTO users (gym_id, branch_id, role, full_name, email, password_hash, status, approved_at, created_at)
SELECT br.gym_id, br.id, 'BRANCH_ADMIN', 'Perf Admin ' || br.branch_code,
       'perf.admin' || substr(br.branch_code, 4, 4)::int || '.' || right(br.branch_code, 1) || '@perf.test', p.pw, 'ACTIVE', br.created_at, br.created_at
FROM branches br, perf_params p WHERE br.branch_code LIKE 'PRF%';

-- Membership plans: monthly and quarterly for all branches
INSERT INTO membership_plans (gym_id, access_type, name, duration_days, price)
SELECT gy.id, 'ALL_BRANCHES', pl.name, pl.days, pl.price
FROM gyms gy CROSS JOIN (VALUES ('Monthly', 30, 1500), ('Quarterly', 90, 4000)) AS pl(name, days, price)
WHERE gy.gym_code LIKE 'PRF%';

-- 3000 members per gym, spread over the 3 branches; 2% still pending approval (perf.m<g>.<n>@perf.test)
INSERT INTO users (gym_id, branch_id, role, user_code, full_name, email, phone, password_hash, status, approved_at, last_login_at, created_at)
SELECT gy.id,
       (SELECT id FROM branches br WHERE br.gym_id = gy.id ORDER BY id OFFSET (n % 3) LIMIT 1),
       'MEMBER', gy.gym_code || '-M' || lpad(n::text, 4, '0'), 'Perf Member ' || gy.gym_code || '-' || n,
       'perf.m' || substr(gy.gym_code, 4)::int || '.' || n || '@perf.test', '9' || lpad((substr(gy.gym_code, 4)::int * 10000 + n)::text, 9, '0'),
       p.pw, CASE WHEN n % 50 = 0 THEN 'PENDING' ELSE 'ACTIVE' END,
       CASE WHEN n % 50 = 0 THEN NULL ELSE now() - (random() * 300 + 60) * interval '1 day' END,
       now() - random() * interval '30 days', now() - (random() * 300 + 60) * interval '1 day'
FROM gyms gy CROSS JOIN generate_series(1, 3000) n, perf_params p
WHERE gy.gym_code LIKE 'PRF%';

INSERT INTO member_profiles (user_id, gym_id, branch_id, gender, date_of_birth, height_cm, fitness_goal, health_data_consent, consent_at,
                             ai_buddy_enabled, ai_consent_at, current_streak, longest_streak, buddy_language)
SELECT u.id, u.gym_id, u.branch_id, (ARRAY['MALE', 'FEMALE', 'OTHER'])[1 + (u.id % 3)::int], date '1975-01-01' + (u.id % 10000)::int,
       150 + (u.id % 40), (ARRAY['WEIGHT_LOSS', 'MUSCLE_GAIN', 'FITNESS'])[1 + (u.id % 3)::int], true, u.created_at,
       u.id % 4 = 0, CASE WHEN u.id % 4 = 0 THEN u.created_at END, (u.id % 12)::int, 12 + (u.id % 30)::int, 'ENGLISH'
FROM users u WHERE u.role = 'MEMBER' AND u.email LIKE '%@perf.test';

-- One current membership per active member; end dates from 30 days ago to 90 days ahead (expired, expiring and renewals due)
INSERT INTO member_memberships (gym_id, branch_id, member_id, plan_id, start_date, end_date, status, amount, created_at)
SELECT u.gym_id, u.branch_id, u.id, mp.id, e.end_date - mp.duration_days + 1, e.end_date,
       CASE WHEN e.end_date < p.today THEN 'EXPIRED' ELSE 'ACTIVE' END, mp.price, now() - interval '60 days'
FROM users u
JOIN perf_params p ON true
JOIN LATERAL (SELECT p.today - 30 + (u.id % 121)::int AS end_date) e ON true
JOIN membership_plans mp ON mp.gym_id = u.gym_id AND mp.name = CASE WHEN u.id % 3 = 0 THEN 'Quarterly' ELSE 'Monthly' END
WHERE u.role = 'MEMBER' AND u.status = 'ACTIVE' AND u.email LIKE '%@perf.test';

-- 90 days of activity. Each member logs on 30-90% of days (some go quiet in the last 2 weeks).
CREATE TEMP TABLE perf_days AS
SELECT u.id AS member_id, u.gym_id, u.branch_id, p.today - d AS log_date, (u.id % 7) AS persona
FROM users u CROSS JOIN generate_series(0, 89) d, perf_params p
WHERE u.role = 'MEMBER' AND u.status = 'ACTIVE' AND u.email LIKE '%@perf.test'
  AND random() < 0.3 + (u.id % 7) * 0.1
  AND NOT (u.id % 10 = 0 AND d < 14);

INSERT INTO daily_health_logs (gym_id, branch_id, member_id, log_date, steps, sleep_minutes, water_glasses, total_calories_burned, created_at)
SELECT gym_id, branch_id, member_id, log_date, 2000 + (random() * 12000)::int, 300 + (random() * 200)::int, (random() * 10)::int,
       (random() * 700)::int, log_date + time '21:00'
FROM perf_days;

INSERT INTO workout_logs (gym_id, branch_id, member_id, log_date, workout_type_id, duration_minutes, calories_burned, created_at)
SELECT gym_id, branch_id, member_id, log_date, 1 + (random() * 19)::int, 20 + (random() * 70)::int, 100 + (random() * 500)::int,
       log_date + time '19:00'
FROM perf_days WHERE random() < 0.55;

INSERT INTO weight_logs (gym_id, branch_id, member_id, log_date, weight_kg, created_at)
SELECT gym_id, branch_id, member_id, log_date, round((55 + (member_id % 40) + random() * 2)::numeric, 1), log_date + time '08:00'
FROM perf_days WHERE extract(isodow FROM log_date) = 1;

-- Check-ins in the attendance branches
INSERT INTO attendance (gym_id, branch_id, member_id, check_in_at, check_out_at)
SELECT d.gym_id, d.branch_id, d.member_id, (d.log_date + time '06:00' + random() * interval '12 hours') AT TIME ZONE 'Asia/Kolkata',
       NULL
FROM perf_days d JOIN branches br ON br.id = d.branch_id AND br.attendance_enabled
WHERE random() < 0.7;
UPDATE attendance SET check_out_at = check_in_at + interval '75 minutes'
WHERE member_id IN (SELECT id FROM users WHERE email LIKE '%@perf.test') AND check_in_at < now() - interval '3 hours';

-- Notifications: membership reminders for members, daily approvals for branch admins
INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, is_read, created_at)
SELECT u.gym_id, u.branch_id, u.id, 'MEMBERSHIP_EXPIRY', 'Your membership ends soon', 'Renew at the front desk.', 'perf-' || k,
       k > 1, now() - k * interval '20 days'
FROM users u CROSS JOIN generate_series(1, 4) k
WHERE u.role = 'MEMBER' AND u.status = 'ACTIVE' AND u.email LIKE '%@perf.test';

-- Pulse Buddy usage: a quarter of the members chat on some days
INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count, tokens_used)
SELECT gym_id, member_id, log_date, 1 + (random() * 6)::int, 200 + (random() * 900)::int
FROM perf_days WHERE member_id % 4 = 0 AND random() < 0.3;

ANALYZE;

SELECT relname AS table_name, n_live_tup AS rows, pg_size_pretty(pg_total_relation_size(relid)) AS size
FROM pg_stat_user_tables ORDER BY pg_total_relation_size(relid) DESC LIMIT 12;
SELECT pg_size_pretty(pg_database_size(current_database())) AS database_size;
