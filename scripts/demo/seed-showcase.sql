-- SYNO showcase demo data: one fictional gym "FitZone Gym" (FITZ01) with 90 days of history.
--
-- LOCAL ONLY. Run it on a fresh local database that the backend has already migrated (Flyway V39).
-- Never run it on Neon or any live database. It refuses to run unless all of these hold:
--   1. the database is named pulseport_showcase;
--   2. the session set the second key first: SET pulseport.demo_seed = 'yes';
--   3. the database has no gym and no user other than platform admins, and FITZ01 does not exist.
-- An empty live database passes check 3, so checks 1 and 2 are what keep it out of production.
-- Dates are relative to today in Asia/Kolkata, and the random numbers are seeded, so every run on a
-- fresh database gives the same data.
--
-- Everything is fictional: names, phones (90000xxxxx) and emails (@example.com / @fitzone.example).
-- Every login uses the documented demo password (see scripts/demo/README.md).
--
-- Usage: see scripts/demo/README.md

\set ON_ERROR_STOP on

-- The hard guard, before anything is written
DO $guard$
BEGIN
    IF current_database() <> 'pulseport_showcase' THEN
        RAISE EXCEPTION 'Refusing to seed demo data into database "%": only pulseport_showcase (local) is allowed.', current_database();
    END IF;
    IF COALESCE(current_setting('pulseport.demo_seed', TRUE), '') <> 'yes' THEN
        RAISE EXCEPTION 'Refusing to seed demo data: run SET pulseport.demo_seed = ''yes'' in this session first (see scripts/demo/README.md).';
    END IF;
END
$guard$;

BEGIN;

DO $seed$
#variable_conflict use_column
DECLARE
    pw CONSTANT TEXT := '$2a$10$HtRFb6lKEkePwgmS5wP5pO6fkRu1N2idnbP7O0aCpq33LliVPtvbe'; -- Showcase@2026
    -- "now" for the data: pulseport.demo_now when the session sets it (screenshots at a chosen time), else the real time
    v_now TIMESTAMPTZ := COALESCE(NULLIF(current_setting('pulseport.demo_now', TRUE), '')::timestamptz, now());
    today DATE := (v_now AT TIME ZONE 'Asia/Kolkata')::date;
    ist CONSTANT TEXT := 'Asia/Kolkata';
    v_plan BIGINT; v_gym BIGINT; b1 BIGINT; b2 BIGINT; v_owner BIGINT; a1 BIGINT; a2 BIGINT; v_admin BIGINT;
    t1 BIGINT; t2 BIGINT; s_id BIGINT;
    p_month BIGINT; p_quarter BIGINT; p_half BIGINT; p_year BIGINT;
    pt12 BIGINT; pt24 BIGINT;
    wt_weights BIGINT; wt_run BIGINT; wt_yoga BIGINT; wt_hiit BIGINT;
    tpl_w BIGINT; tpl_d BIGINT;
    demo BIGINT; m BIGINT; branch BIGINT; mp BIGINT; mm BIGINT; e BIGINT; wl BIGINT; c BIGINT;
    receipt INT := 0;
    n INT; d DATE; i INT; k INT; kind TEXT; dur INT; st INT; plan_id BIGINT; plan_days INT; v_price NUMERIC;
    start_d DATE; end_d DATE; joined DATE; check_in TIMESTAMPTZ; prob NUMERIC;
    modes TEXT[] := ARRAY['UPI', 'CASH', 'CARD', 'UPI', 'BANK'];
    firsts TEXT[] := ARRAY['Ananya','Rohan','Priya','Arjun','Sneha','Vikram','Kavya','Aditya','Ishita','Rahul',
        'Meera','Karan','Pooja','Siddharth','Neha','Aman','Riya','Varun','Tanvi','Nikhil',
        'Shreya','Yash','Divya','Harsh','Anjali','Kunal','Simran','Manav','Aditi','Pranav',
        'Nisha','Dev','Ritika','Abhishek','Sakshi','Mohit','Payal','Gaurav','Isha','Tushar'];
    lasts TEXT[] := ARRAY['Sharma','Verma','Patel','Joshi','Gupta','Mehta','Iyer','Choudhary','Malhotra','Agarwal',
        'Saxena','Kulkarni','Rathore','Bhatt','Pandey','Mishra','Nair','Kapoor','Desai','Jain',
        'Tiwari','Yadav','Reddy','Sinha','Shukla','Dubey','Arora','Bansal','Khanna','Chauhan',
        'Sethi','Rawat','Thakur','Bajaj','Goyal','Rastogi','Soni','Dixit','Vyas','Mathur'];
    -- status per member index: A active, X expiring in 2-5 days, E expired, P pending, F frozen, I inactive
    kinds TEXT[] := ARRAY['A','A','A','X','A','E','A','A','F','A','P','A','X','A','E','A','A','I','A','A',
                          'X','A','P','A','E','A','A','F','A','A','P','A','E','A','A','I','A','A','A','A'];
    members BIGINT[] := '{}';
BEGIN
    PERFORM setseed(0.2026);

    IF EXISTS (SELECT 1 FROM gyms WHERE gym_code = 'FITZ01') THEN
        RAISE EXCEPTION 'FITZ01 exists already: the showcase data is loaded. Recreate the database to load it again.';
    END IF;
    IF EXISTS (SELECT 1 FROM gyms) OR (SELECT COUNT(*) FROM users WHERE role <> 'PLATFORM_ADMIN') > 0 THEN
        RAISE EXCEPTION 'This database already has gyms or users. The showcase seed only runs on a fresh local database.';
    END IF;

    -- ── Platform: plan, admin ───────────────────────────────────────────────────────────────
    INSERT INTO subscription_plans (name, billing_cycle, price, max_branches, max_members, ai_buddy_enabled,
                                    ai_daily_limit_per_member, is_active, description, benefits, features)
    VALUES ('Showcase Pro', 'YEARLY', 29999, 5, 500, TRUE, 20, TRUE, 'Every SYNO feature for growing gyms',
            '["All features", "Pulsy AI buddy", "Up to 5 branches", "Priority support"]',
            '["ENQUIRIES","SELF_CHECK_IN","FREEZE","PERSONAL_TRAINING","CLASSES","WORKOUT_PLANS","REFERRALS","STAFF_ATTENDANCE","MONEY_DASHBOARD","WHATSAPP_TOOLS","HEALTH_SYNC"]')
    RETURNING id INTO v_plan;

    INSERT INTO users (role, full_name, email, phone, password_hash, status, must_change_password, ui_language, created_at)
    VALUES ('PLATFORM_ADMIN', 'Showcase Admin', 'admin@showcase.example', '9000000000', pw, 'ACTIVE', FALSE, 'en', v_now - INTERVAL '200 days')
    RETURNING id INTO v_admin;

    -- ── Gym, branches, owner, branch admins ─────────────────────────────────────────────────
    INSERT INTO gyms (gym_code, name, owner_name, email, phone, address, city, state, timezone, status, created_at,
                      approved_at, last_branch_no, last_member_no, referral_reward_days, next_receipt_no,
                      monthly_report_enabled, monthly_report_sent_for)
    VALUES ('FITZ01', 'FitZone Gym', 'Rohit Malhotra', 'owner@fitzone.example', '9000000001',
            '12 Scheme No. 54, Vijay Nagar', 'Indore', 'Madhya Pradesh', ist, 'ACTIVE', v_now - INTERVAL '130 days',
            v_now - INTERVAL '128 days', 2, 40, 7, 1, TRUE, to_char(today - INTERVAL '1 month', 'YYYY-MM'))
    RETURNING id INTO v_gym;

    INSERT INTO gym_subscriptions (gym_id, plan_id, start_date, end_date, grace_end_date, status, amount_paid, payment_note,
                                   created_by, created_at)
    VALUES (v_gym, v_plan, today - 128, today + 237, today + 244, 'ACTIVE', 29999, 'Showcase: paid by UPI', v_admin,
            v_now - INTERVAL '128 days');

    INSERT INTO branches (gym_id, branch_code, name, address, city, phone, status, member_qr_token, checkin_token,
                          attendance_enabled, created_at, latitude, longitude, geofence_enabled, geofence_radius_m)
    VALUES (v_gym, 'FITZ01-B01', 'Vijay Nagar', '12 Scheme No. 54, Vijay Nagar', 'Indore', '9000000002', 'ACTIVE',
            md5('fitz-b01-join'), md5('fitz-b01-checkin'), TRUE, v_now - INTERVAL '128 days', 22.7533, 75.8937, FALSE, 200)
    RETURNING id INTO b1;
    INSERT INTO branches (gym_id, branch_code, name, address, city, phone, status, member_qr_token, checkin_token,
                          attendance_enabled, created_at, latitude, longitude, geofence_enabled, geofence_radius_m)
    VALUES (v_gym, 'FITZ01-B02', 'Palasia', '7 New Palasia Main Road', 'Indore', '9000000003', 'ACTIVE',
            md5('fitz-b02-join'), md5('fitz-b02-checkin'), TRUE, v_now - INTERVAL '100 days', 22.7244, 75.8839, FALSE, 200)
    RETURNING id INTO b2;

    INSERT INTO users (gym_id, role, full_name, email, phone, password_hash, status, must_change_password, ui_language,
                       approved_at, created_at, last_login_at)
    VALUES (v_gym, 'GYM_OWNER', 'Rohit Malhotra', 'owner@fitzone.example', '9000000001', pw, 'ACTIVE', FALSE, 'en',
            v_now - INTERVAL '128 days', v_now - INTERVAL '130 days', v_now - INTERVAL '2 hours')
    RETURNING id INTO v_owner;
    INSERT INTO users (gym_id, branch_id, role, full_name, email, phone, password_hash, status, must_change_password,
                       ui_language, staff_code, approved_at, created_at, last_login_at)
    VALUES (v_gym, b1, 'BRANCH_ADMIN', 'Neha Kulkarni', 'vijaynagar@fitzone.example', '9000000004', pw, 'ACTIVE', FALSE,
            'en', 'FITZ01-B01-M1', v_now - INTERVAL '127 days', v_now - INTERVAL '127 days', v_now - INTERVAL '1 hour')
    RETURNING id INTO a1;
    INSERT INTO users (gym_id, branch_id, role, full_name, email, phone, password_hash, status, must_change_password,
                       ui_language, staff_code, approved_at, created_at, last_login_at)
    VALUES (v_gym, b2, 'BRANCH_ADMIN', 'Sameer Khan', 'palasia@fitzone.example', '9000000005', pw, 'ACTIVE', FALSE,
            'hi', 'FITZ01-B02-M1', v_now - INTERVAL '99 days', v_now - INTERVAL '99 days', v_now - INTERVAL '5 hours')
    RETURNING id INTO a2;

    -- ── Trainers and staff with attendance ──────────────────────────────────────────────────
    INSERT INTO trainers (gym_id, branch_id, name, phone, speciality, commission_percent, active, created_at)
    VALUES (v_gym, b1, 'Vikas Rathore', '9000000006', 'Strength and conditioning', 40, TRUE, v_now - INTERVAL '120 days')
    RETURNING id INTO t1;
    INSERT INTO trainers (gym_id, branch_id, name, phone, speciality, commission_percent, active, created_at)
    VALUES (v_gym, b2, 'Pooja Nair', '9000000007', 'Yoga and mobility', 35, TRUE, v_now - INTERVAL '95 days')
    RETURNING id INTO t2;

    INSERT INTO staff_members (gym_id, branch_id, staff_type, user_id, trainer_id, name, phone, monthly_salary, weekly_off, active, created_at)
    VALUES (v_gym, b1, 'BRANCH_ADMIN', a1, NULL, 'Neha Kulkarni', '9000000004', 15000, 7, TRUE, v_now - INTERVAL '120 days'),
           (v_gym, b2, 'BRANCH_ADMIN', a2, NULL, 'Sameer Khan', '9000000005', 14000, 1, TRUE, v_now - INTERVAL '95 days'),
           (v_gym, b1, 'TRAINER', NULL, t1, 'Vikas Rathore', '9000000006', 16000, 7, TRUE, v_now - INTERVAL '120 days'),
           (v_gym, b2, 'TRAINER', NULL, t2, 'Pooja Nair', '9000000007', 15000, 2, TRUE, v_now - INTERVAL '95 days'),
           (v_gym, b1, 'RECEPTION', NULL, NULL, 'Lata Bhatt', '9000000008', 9000, 7, TRUE, v_now - INTERVAL '110 days'),
           (v_gym, b2, 'CLEANING', NULL, NULL, 'Ramesh Soni', '9000000009', 7000, 7, TRUE, v_now - INTERVAL '90 days');
    FOR s_id IN SELECT id FROM staff_members WHERE gym_id = v_gym LOOP
        FOR i IN 0..59 LOOP
            d := today - i;
            CONTINUE WHEN EXTRACT(ISODOW FROM d) = (SELECT weekly_off FROM staff_members WHERE id = s_id);
            prob := random();
            INSERT INTO staff_attendance (gym_id, branch_id, staff_id, work_date, status, check_in, check_out, recorded_by, created_at)
            SELECT v_gym, sm.branch_id, s_id, d,
                   CASE WHEN prob < 0.88 THEN 'PRESENT' WHEN prob < 0.94 THEN 'HALF_DAY' WHEN prob < 0.98 THEN 'PAID_LEAVE' ELSE 'UNPAID_LEAVE' END,
                   CASE WHEN prob < 0.94 THEN (d + TIME '06:00' + (random() * INTERVAL '40 minutes')) AT TIME ZONE ist END,
                   CASE WHEN prob < 0.88 AND i > 0 THEN (d + TIME '14:00' + (random() * INTERVAL '60 minutes')) AT TIME ZONE ist
                        WHEN prob < 0.94 AND i > 0 THEN (d + TIME '10:30') AT TIME ZONE ist END,
                   CASE WHEN sm.branch_id = b1 THEN a1 ELSE a2 END, v_now
            FROM staff_members sm WHERE sm.id = s_id;
        END LOOP;
    END LOOP;

    -- ── Membership plans and PT packages ────────────────────────────────────────────────────
    INSERT INTO membership_plans (gym_id, access_type, name, duration_days, price, is_active, created_at, description, benefits)
    VALUES (v_gym, 'ALL_BRANCHES', 'Monthly', 30, 1500, TRUE, v_now - INTERVAL '128 days', 'Gym floor, both branches',
            '["Gym floor", "Both branches", "Locker"]') RETURNING id INTO p_month;
    INSERT INTO membership_plans (gym_id, access_type, name, duration_days, price, is_active, created_at, description, benefits)
    VALUES (v_gym, 'ALL_BRANCHES', 'Quarterly', 90, 4000, TRUE, v_now - INTERVAL '128 days', 'Three months, best for beginners',
            '["Gym floor", "Both branches", "1 diet consult", "Group classes"]') RETURNING id INTO p_quarter;
    INSERT INTO membership_plans (gym_id, access_type, name, duration_days, price, is_active, created_at, description, benefits)
    VALUES (v_gym, 'ALL_BRANCHES', 'Half-yearly', 180, 7500, TRUE, v_now - INTERVAL '128 days', 'Six months with classes',
            '["Gym floor", "Both branches", "Group classes", "2 diet consults"]') RETURNING id INTO p_half;
    INSERT INTO membership_plans (gym_id, access_type, name, duration_days, price, is_active, created_at, description, benefits)
    VALUES (v_gym, 'ALL_BRANCHES', 'Yearly', 365, 13000, TRUE, v_now - INTERVAL '128 days', 'Best value',
            '["Gym floor", "Both branches", "Group classes", "Monthly body check", "Guest pass"]') RETURNING id INTO p_year;

    INSERT INTO pt_packages (gym_id, name, sessions, validity_days, price, active, created_at)
    VALUES (v_gym, 'PT 12 sessions', 12, 45, 6000, TRUE, v_now - INTERVAL '120 days') RETURNING id INTO pt12;
    INSERT INTO pt_packages (gym_id, name, sessions, validity_days, price, active, created_at)
    VALUES (v_gym, 'PT 24 sessions', 24, 90, 11000, TRUE, v_now - INTERVAL '120 days') RETURNING id INTO pt24;

    SELECT id INTO wt_weights FROM workout_types WHERE name = 'Weight training (general)';
    SELECT id INTO wt_run FROM workout_types WHERE name = 'Treadmill jogging';
    SELECT id INTO wt_yoga FROM workout_types WHERE name = 'Yoga';
    SELECT id INTO wt_hiit FROM workout_types WHERE name = 'Circuit training / HIIT';

    -- ── Members ─────────────────────────────────────────────────────────────────────────────
    FOR n IN 1..40 LOOP
        kind := kinds[n];
        branch := CASE WHEN n % 3 = 0 THEN b2 ELSE b1 END;
        INSERT INTO users (gym_id, branch_id, role, user_code, full_name, email, phone, password_hash, status,
                           must_change_password, approved_by, approved_at, ui_language, created_at, last_login_at, referral_code)
        VALUES (v_gym, branch, 'MEMBER', CASE WHEN kind <> 'P' THEN 'FITZ01-M' || lpad(n::text, 4, '0') END,
                firsts[n] || ' ' || lasts[n],
                CASE WHEN n = 1 THEN 'member@fitzone.example' ELSE lower(firsts[n] || '.' || lasts[n]) || '@example.com' END,
                '90000' || lpad((100 + n)::text, 5, '0'), pw,
                CASE kind WHEN 'P' THEN 'PENDING' WHEN 'I' THEN 'INACTIVE' ELSE 'ACTIVE' END, FALSE,
                CASE WHEN kind <> 'P' THEN CASE WHEN branch = b1 THEN a1 ELSE a2 END END,
                CASE WHEN kind <> 'P' THEN v_now - ((CASE WHEN n >= 37 THEN (n - 34) * 3 ELSE 60 + n * 2 END) || ' days')::interval END,
                CASE WHEN n IN (7, 16, 25) THEN 'hi' ELSE 'en' END,
                v_now - ((CASE WHEN n >= 37 THEN (n - 34) * 3 + 1 ELSE 62 + n * 2 END) || ' days')::interval,
                CASE WHEN kind IN ('A', 'X', 'F') THEN v_now - ((n % 5) || ' hours')::interval END,
                CASE WHEN n = 1 THEN 'ANANYA26' END)
        RETURNING id INTO m;
        members := members || m;

        CONTINUE WHEN kind = 'P';
        INSERT INTO member_profiles (user_id, gym_id, branch_id, gender, date_of_birth, height_cm, fitness_goal, step_goal,
                                     sleep_goal_minutes, water_goal, current_streak, longest_streak, health_data_consent,
                                     consent_at, ai_buddy_enabled, ai_consent_at, buddy_name, buddy_language, created_at, report_email_enabled)
        VALUES (m, v_gym, branch, CASE WHEN n % 2 = 1 THEN 'FEMALE' ELSE 'MALE' END, DATE '1990-01-01' + (n * 97 % 4000),
                150 + (n * 7 % 35), (ARRAY['WEIGHT_LOSS','MUSCLE_GAIN','FITNESS'])[1 + n % 3], 8000, 450, 8, 0, 0,
                kind <> 'I', v_now - ((60 + n * 2) || ' days')::interval, n = 1 OR n % 4 = 0,
                CASE WHEN n = 1 OR n % 4 = 0 THEN v_now - ((55 + n) || ' days')::interval END, 'Pulsy',
                CASE WHEN n IN (7, 16, 25) THEN 'HINDI' ELSE 'ENGLISH' END, v_now - ((60 + n * 2) || ' days')::interval, TRUE);

        -- Memberships: the current one, then the renewals before it back to the join date (the money
        -- trend and the receipts list); receipt numbers are given in date order after the loop
        plan_id := CASE n % 4 WHEN 0 THEN p_month WHEN 1 THEN p_quarter WHEN 2 THEN p_month ELSE p_half END;
        IF n = 1 THEN plan_id := p_quarter; END IF;
        SELECT duration_days, price INTO plan_days, v_price FROM membership_plans WHERE id = plan_id;
        joined := (SELECT (approved_at AT TIME ZONE ist)::date FROM users WHERE id = m);
        end_d := CASE kind
            WHEN 'X' THEN today + (2 + n % 4)
            WHEN 'E' THEN today - (3 + n % 20)
            WHEN 'I' THEN today - 40
            ELSE today + (10 + (n * 13) % (plan_days - 10)) END;
        IF n = 1 THEN end_d := today + 50; END IF;
        start_d := GREATEST(end_d - plan_days + 1, joined);
        INSERT INTO member_memberships (gym_id, branch_id, member_id, plan_id, start_date, end_date, status, amount,
                                        notes, payment_mode, receipt_no, created_by, created_at)
        VALUES (v_gym, branch, m, plan_id, start_d, end_d, CASE WHEN end_d < today THEN 'EXPIRED' ELSE 'ACTIVE' END,
                CASE WHEN n % 7 = 0 THEN v_price - 500 ELSE v_price END, CASE WHEN n % 7 = 0 THEN 'Festival offer' END,
                modes[1 + (n + 2) % 5], 'T' || n, CASE WHEN branch = b1 THEN a1 ELSE a2 END,
                (start_d + TIME '11:00' + (n || ' minutes')::interval) AT TIME ZONE ist)
        RETURNING id INTO mm;
        i := 0;
        WHILE start_d - plan_days >= joined - 5 LOOP
            i := i + 1;
            end_d := start_d - 1;
            start_d := end_d - plan_days + 1;
            INSERT INTO member_memberships (gym_id, branch_id, member_id, plan_id, start_date, end_date, status, amount,
                                            notes, payment_mode, receipt_no, created_by, created_at)
            VALUES (v_gym, branch, m, plan_id, start_d, end_d, 'EXPIRED', v_price, NULL, modes[1 + (n + i) % 5], 'T' || n || '-' || i,
                    CASE WHEN branch = b1 THEN a1 ELSE a2 END, (start_d + TIME '10:30' + (n || ' minutes')::interval) AT TIME ZONE ist);
        END LOOP;

        IF kind = 'F' THEN
            INSERT INTO membership_freezes (gym_id, branch_id, member_id, membership_id, start_date, end_date, days,
                                            days_returned, reason, created_by, created_at)
            VALUES (v_gym, branch, m, mm, today - 3, today + 11, 15, 0, 'Travelling for work', CASE WHEN branch = b1 THEN a1 ELSE a2 END,
                    v_now - INTERVAL '4 days');
            UPDATE member_memberships SET end_date = end_date + 15 WHERE id = mm;
        END IF;
    END LOOP;
    demo := members[1];
    UPDATE member_memberships mm2 SET receipt_no = 'R' || lpad(q.rn::text, 5, '0')
    FROM (SELECT id, row_number() OVER (ORDER BY created_at, id) AS rn FROM member_memberships WHERE gym_id = v_gym) q
    WHERE mm2.id = q.id;
    SELECT COUNT(*) INTO receipt FROM member_memberships WHERE gym_id = v_gym;
    UPDATE gyms SET next_receipt_no = receipt + 1 WHERE id = v_gym;

    -- ── Activity: 90 days of visits, logs, weights and workouts ─────────────────────────────
    FOR n IN 1..40 LOOP
        CONTINUE WHEN kinds[n] IN ('P');
        m := members[n];
        SELECT branch_id, (approved_at AT TIME ZONE ist)::date INTO branch, joined FROM users WHERE id = m;
        prob := CASE WHEN n = 1 THEN 0.80 WHEN kinds[n] = 'I' THEN 0.15 WHEN kinds[n] = 'E' THEN 0.35 ELSE 0.30 + (n % 5) * 0.08 END;
        FOR i IN 0..89 LOOP
            d := today - i;
            CONTINUE WHEN d < joined;
            -- the inactive and expired members stopped coming a while ago; the frozen ones are away
            CONTINUE WHEN kinds[n] = 'I' AND i < 45;
            CONTINUE WHEN kinds[n] = 'E' AND i < 12;
            CONTINUE WHEN kinds[n] = 'F' AND i < 4;
            IF random() < prob OR (i = 0 AND n % 4 = 1) THEN
                check_in := (d + (CASE WHEN n % 2 = 0 THEN TIME '06:15' ELSE TIME '18:30' END) + (random() * INTERVAL '90 minutes')) AT TIME ZONE ist;
                -- today: some members (the demo member among them) are inside right now, punched in a little while ago
                IF i = 0 AND n % 4 = 1 THEN check_in := v_now - ((30 + n * 2) || ' minutes')::interval; END IF;
                IF i = 0 AND check_in > v_now THEN CONTINUE; END IF;
                dur := 50 + (random() * 40)::int;
                INSERT INTO attendance (gym_id, branch_id, member_id, check_in_at, check_out_at, recorded_by, method)
                VALUES (v_gym, CASE WHEN n % 9 = 0 AND i % 5 = 0 THEN CASE WHEN branch = b1 THEN b2 ELSE b1 END ELSE branch END, m,
                        check_in, CASE WHEN i = 0 AND n % 4 = 1 THEN NULL ELSE check_in + (dur || ' minutes')::interval END,
                        CASE WHEN i % 3 = 0 THEN CASE WHEN branch = b1 THEN a1 ELSE a2 END END,
                        (ARRAY['APP', 'SELF', 'STAFF'])[1 + (i + n) % 3]);

                -- a workout on most visit days, for members who log (the demo member always does)
                IF kinds[n] NOT IN ('I') AND (n = 1 OR random() < 0.55) THEN
                    k := (i + n) % (CASE WHEN n = 1 THEN 7 ELSE 4 END);
                    -- the demo member trains upper body far more than legs, so the balance has a story
                    kind := CASE WHEN n = 1 THEN (ARRAY['PUSH', 'PULL', 'CARDIO', 'PUSH', 'PULL', 'LEGS', 'CARDIO'])[1 + k]
                                 ELSE (ARRAY['PUSH', 'PULL', 'LEGS', 'CARDIO'])[1 + k] END;
                    IF n = 1 AND kind = 'LEGS' AND i < 30 THEN kind := 'PUSH'; END IF;
                    INSERT INTO workout_logs (gym_id, branch_id, member_id, log_date, workout_type_id, duration_minutes,
                                              calories_burned, source, created_at, effort)
                    VALUES (v_gym, branch, m, d, CASE kind WHEN 'CARDIO' THEN wt_run ELSE wt_weights END, dur,
                            (dur * CASE kind WHEN 'CARDIO' THEN 7.0 ELSE 5.0 END * 68 / 60)::int, 'MANUAL',
                            LEAST(check_in + (dur || ' minutes')::interval, v_now - INTERVAL '5 minutes'), 2 + (random() * 3)::int)
                    RETURNING id INTO wl;
                    INSERT INTO workout_log_body_parts (workout_log_id, body_part)
                    SELECT wl, unnest(CASE kind WHEN 'PUSH' THEN ARRAY['CHEST', 'SHOULDERS', 'ARMS'] WHEN 'PULL' THEN ARRAY['BACK', 'ARMS']
                                                WHEN 'LEGS' THEN ARRAY['LEGS', 'CORE'] ELSE ARRAY['CARDIO'] END);
                    INSERT INTO workout_log_exercises (workout_log_id, position, exercise_id, sets, reps, weight_kg)
                    SELECT wl, x.pos - 1, ex.id, x.sets, x.reps, x.kg + CASE WHEN x.kg IS NULL THEN NULL ELSE ((89 - i) / 15) * 2.5 END
                    FROM (SELECT * FROM (VALUES
                            ('PUSH', 1, 'Bench press', 4, 8, 40.0), ('PUSH', 2, 'Overhead press', 3, 10, 20.0), ('PUSH', 3, 'Triceps pushdown', 3, 12, 15.0),
                            ('PULL', 1, 'Lat pulldown', 4, 10, 35.0), ('PULL', 2, 'Seated cable row', 3, 12, 30.0), ('PULL', 3, 'Barbell curl', 3, 10, 15.0),
                            ('LEGS', 1, 'Squat', 4, 8, 50.0), ('LEGS', 2, 'Leg press', 3, 12, 80.0), ('LEGS', 3, 'Plank', 3, NULL, NULL),
                            ('CARDIO', 1, 'Treadmill', NULL, NULL, NULL)) v(k, pos, name, sets, reps, kg) WHERE v.k = kind) x
                    JOIN exercises ex ON ex.name = x.name;
                END IF;
            END IF;

            -- daily log for consenting members on most days (the demo member nearly every day)
            IF kinds[n] NOT IN ('I', 'E') AND random() < (CASE WHEN n = 1 THEN 0.96 ELSE 0.55 END) AND NOT (i = 0 AND n <> 1) THEN
                st := CASE WHEN n = 1 THEN 6500 + (random() * 6000)::int ELSE 3500 + (random() * 8000)::int END;
                INSERT INTO daily_health_logs (gym_id, branch_id, member_id, log_date, steps, sleep_minutes, water_glasses,
                                               total_calories_burned, source, created_at, steps_source, sleep_source, mood)
                VALUES (v_gym, branch, m, d, st, 360 + (random() * 120)::int, (5 + random() * 5)::int,
                        (st * 0.04)::int, 'MANUAL', LEAST((d + TIME '21:00') AT TIME ZONE ist, v_now - INTERVAL '15 minutes'),
                        CASE WHEN n = 1 AND i % 2 = 0 THEN 'MOBILE_APP' ELSE 'MANUAL' END, 'MANUAL', 2 + (random() * 3)::int);
            END IF;

            -- weekly weights (the demo member is slowly losing weight)
            IF i % 7 = 0 AND kinds[n] NOT IN ('I', 'E') AND (n = 1 OR n % 3 = 0) THEN
                INSERT INTO weight_logs (gym_id, branch_id, member_id, log_date, weight_kg, created_at, source)
                VALUES (v_gym, branch, m, d, round((CASE WHEN n = 1 THEN 66.0 ELSE 60.0 + n END + i * 0.035 + random() * 0.4)::numeric, 1),
                        (d + TIME '07:00') AT TIME ZONE ist, 'MANUAL');
            END IF;
        END LOOP;
    END LOOP;

    UPDATE workout_logs SET calories_burned = GREATEST(calories_burned, 1) WHERE gym_id = v_gym;
    UPDATE daily_health_logs l SET total_calories_burned = l.total_calories_burned
        + COALESCE((SELECT SUM(w.calories_burned) FROM workout_logs w WHERE w.member_id = l.member_id AND w.log_date = l.log_date), 0)
        WHERE l.gym_id = v_gym;

    -- ── Workout and diet plans with ticks ───────────────────────────────────────────────────
    INSERT INTO plan_templates (gym_id, kind, name, description, workout, active, created_by, created_at, updated_at)
    VALUES (v_gym, 'WORKOUT', 'Push Pull Legs', '3-day split for intermediates',
            '{"days": [{"name": "Push", "exercises": [{"name": "Bench press", "sets": 4, "reps": "8-10", "restSeconds": 90},
                                                       {"name": "Overhead press", "sets": 3, "reps": "10", "restSeconds": 90},
                                                       {"name": "Triceps pushdown", "sets": 3, "reps": "12", "restSeconds": 60}]},
                       {"name": "Pull", "exercises": [{"name": "Lat pulldown", "sets": 4, "reps": "10", "restSeconds": 90},
                                                       {"name": "Seated cable row", "sets": 3, "reps": "12", "restSeconds": 60},
                                                       {"name": "Barbell curl", "sets": 3, "reps": "10", "restSeconds": 60}]},
                       {"name": "Legs", "exercises": [{"name": "Squat", "sets": 4, "reps": "8", "restSeconds": 120},
                                                       {"name": "Leg press", "sets": 3, "reps": "12", "restSeconds": 90},
                                                       {"name": "Plank", "sets": 3, "reps": "45 s", "restSeconds": 45}]}]}',
            TRUE, v_owner, v_now - INTERVAL '80 days', v_now - INTERVAL '80 days')
    RETURNING id INTO tpl_w;
    INSERT INTO plan_templates (gym_id, kind, name, description, diet, active, created_by, created_at, updated_at)
    VALUES (v_gym, 'DIET', 'Lean veg diet', 'High protein vegetarian plan',
            '{"meals": [{"name": "Breakfast", "time": "08:00", "items": ["Oats with milk", "2 boiled eggs or paneer bhurji"]},
                        {"name": "Lunch", "time": "13:30", "items": ["2 rotis", "Dal", "Sabzi", "Curd"]},
                        {"name": "Snack", "time": "17:00", "items": ["Sprouts chaat", "Green tea"]},
                        {"name": "Dinner", "time": "20:30", "items": ["Grilled paneer", "Salad", "1 roti"]}]}',
            TRUE, v_owner, v_now - INTERVAL '80 days', v_now - INTERVAL '80 days')
    RETURNING id INTO tpl_d;

    FOR n IN 1..40 LOOP
        CONTINUE WHEN kinds[n] NOT IN ('A', 'X', 'F') OR (n > 1 AND n % 3 <> 1);
        m := members[n];
        SELECT branch_id INTO branch FROM users WHERE id = m;
        INSERT INTO member_plans (gym_id, branch_id, member_id, template_id, kind, name, description, workout, start_date, active, assigned_by, created_at)
        SELECT v_gym, branch, m, tpl_w, 'WORKOUT', name, description, workout, today - 45, TRUE, CASE WHEN branch = b1 THEN a1 ELSE a2 END,
               v_now - INTERVAL '45 days' FROM plan_templates WHERE id = tpl_w
        RETURNING id INTO mp;
        INSERT INTO member_plans (gym_id, branch_id, member_id, template_id, kind, name, description, diet, start_date, active, assigned_by, created_at)
        SELECT v_gym, branch, m, tpl_d, 'DIET', name, description, diet, today - 45, TRUE, CASE WHEN branch = b1 THEN a1 ELSE a2 END,
               v_now - INTERVAL '45 days' FROM plan_templates WHERE id = tpl_d;
        INSERT INTO workout_completions (gym_id, branch_id, member_id, member_plan_id, done_date, day_index, created_at)
        SELECT v_gym, branch, m, mp, x.d, ((x.d - (today - 45)) % 3)::smallint, (x.d + TIME '20:00') AT TIME ZONE ist
        FROM (SELECT DISTINCT w.log_date AS d FROM workout_logs w WHERE w.member_id = m AND w.log_date >= today - 45) x;
        INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, is_read, read_at, sent_via, created_at)
        VALUES (v_gym, branch, m, 'PLAN_ASSIGNED', 'New workout plan', 'Your workout plan "Push Pull Legs" is ready. Open it to see what to do.',
                'PLAN:' || mp, TRUE, v_now - INTERVAL '44 days', 'IN_APP', v_now - INTERVAL '45 days');
    END LOOP;

    -- ── Badges and streaks ──────────────────────────────────────────────────────────────────
    INSERT INTO member_badges (gym_id, member_id, badge_code, earned_at)
    VALUES (v_gym, demo, 'FIRST_LOG', v_now - INTERVAL '88 days'), (v_gym, demo, 'STREAK_3', v_now - INTERVAL '85 days'),
           (v_gym, demo, 'STREAK_7', v_now - INTERVAL '80 days'), (v_gym, demo, 'STEPS_10K', v_now - INTERVAL '70 days'),
           (v_gym, demo, 'SLEEP_CHAMP_7', v_now - INTERVAL '50 days'), (v_gym, demo, 'WORKOUT_20', v_now - INTERVAL '40 days'),
           (v_gym, demo, 'STREAK_30', v_now - INTERVAL '20 days');
    INSERT INTO member_badges (gym_id, member_id, badge_code, earned_at)
    SELECT v_gym, u.id, b.code, v_now - ((10 + u.id % 60) || ' days')::interval
    FROM users u CROSS JOIN (VALUES ('FIRST_LOG'), ('STREAK_3'), ('STEPS_10K')) b(code)
    WHERE u.gym_id = v_gym AND u.role = 'MEMBER' AND u.id <> demo AND u.status = 'ACTIVE' AND (u.id % 2 = 0 OR b.code = 'FIRST_LOG');
    UPDATE member_profiles SET current_streak = 12, longest_streak = 34 WHERE user_id = demo;
    UPDATE member_profiles p SET current_streak = (p.user_id % 6), longest_streak = 5 + (p.user_id % 15)
        WHERE p.gym_id = v_gym AND p.user_id <> demo;

    -- ── PT packages and sessions ────────────────────────────────────────────────────────────
    FOR n IN 1..40 LOOP
        CONTINUE WHEN n NOT IN (1, 2, 5, 8, 12, 14);
        m := members[n];
        SELECT branch_id INTO branch FROM users WHERE id = m;
        k := CASE WHEN n IN (1, 8) THEN 24 ELSE 12 END;
        INSERT INTO member_pt_packages (gym_id, branch_id, member_id, package_id, trainer_id, package_name, sessions_total, sessions_used,
                                        start_date, end_date, amount, status, created_by, created_at)
        VALUES (v_gym, branch, m, CASE WHEN k = 24 THEN pt24 ELSE pt12 END, CASE WHEN branch = b1 THEN t1 ELSE t2 END,
                'PT ' || k || ' sessions', k, 0, today - 4 - n * 4, today - 4 - n * 4 + CASE WHEN k = 24 THEN 89 ELSE 44 END,
                CASE WHEN k = 24 THEN 11000 ELSE 6000 END, 'ACTIVE', CASE WHEN branch = b1 THEN a1 ELSE a2 END,
                ((today - 4 - n * 4) + TIME '12:00') AT TIME ZONE ist)
        RETURNING id INTO e;
        INSERT INTO pt_sessions (gym_id, branch_id, member_package_id, member_id, trainer_id, session_date, note, created_by, created_at)
        SELECT v_gym, branch, e, m, CASE WHEN branch = b1 THEN t1 ELSE t2 END, today - 4 - n * 4 + g * 3,
               (ARRAY['Form check on squats', 'Upper body strength', 'Mobility and core', NULL])[1 + g % 4],
               CASE WHEN branch = b1 THEN a1 ELSE a2 END, ((today - 4 - n * 4 + g * 3) + TIME '19:00') AT TIME ZONE ist
        FROM generate_series(0, CASE WHEN n = 1 THEN 9 ELSE 5 END) g WHERE today - 4 - n * 4 + g * 3 <= today;
        UPDATE member_pt_packages SET sessions_used = (SELECT COUNT(*) FROM pt_sessions WHERE member_package_id = e) WHERE id = e;
    END LOOP;

    -- ── Referrals: the demo member brought two friends ──────────────────────────────────────
    INSERT INTO member_referrals (gym_id, branch_id, referrer_id, referred_id, status, reward_days, membership_id, rewarded_at, created_at)
    VALUES (v_gym, b1, demo, members[10], 'REWARDED', 7,
            (SELECT id FROM member_memberships WHERE member_id = members[10] ORDER BY id DESC LIMIT 1), v_now - INTERVAL '30 days', v_now - INTERVAL '40 days'),
           (v_gym, b1, demo, members[11], 'PENDING', NULL, NULL, NULL, v_now - INTERVAL '2 days');
    INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, is_read, read_at, sent_via, created_at)
    VALUES (v_gym, b1, demo, 'REFERRAL_REWARD', 'You earned 7 bonus days', 'Your friend ' || firsts[10] || ' joined FitZone Gym. 7 days were added to your membership.',
            'REFERRAL:' || members[10], TRUE, v_now - INTERVAL '29 days', 'IN_APP', v_now - INTERVAL '30 days');

    -- ── Classes with bookings and a waitlist ────────────────────────────────────────────────
    INSERT INTO gym_classes (gym_id, branch_id, name, trainer_id, day_of_week, start_time, duration_minutes, capacity, active, created_at)
    VALUES (v_gym, b1, 'Morning Yoga', t1, 1, TIME '07:00', 60, 12, TRUE, v_now - INTERVAL '100 days'),
           (v_gym, b1, 'Morning Yoga', t1, 3, TIME '07:00', 60, 12, TRUE, v_now - INTERVAL '100 days'),
           (v_gym, b1, 'Zumba', t1, 5, TIME '18:30', 45, 6, TRUE, v_now - INTERVAL '100 days'),
           (v_gym, b2, 'HIIT Blast', t2, 6, TIME '08:00', 45, 8, TRUE, v_now - INTERVAL '90 days'),
           (v_gym, b2, 'Power Yoga', t2, 2, TIME '19:00', 60, 10, TRUE, v_now - INTERVAL '90 days');
    FOR c IN SELECT id FROM gym_classes WHERE gym_id = v_gym LOOP
        -- the last 3 weeks (attended or no-show) and the next occurrence (booked, the Zumba class full with a waitlist)
        FOR k IN -3..0 LOOP
            SELECT d0 INTO d FROM (SELECT today + ((gc.day_of_week - EXTRACT(ISODOW FROM today)::int + 7) % 7) + k * 7 AS d0
                                   FROM gym_classes gc WHERE gc.id = c) q;
            i := 0;
            FOR n IN SELECT generate_series(1, 40) LOOP
                CONTINUE WHEN kinds[n] NOT IN ('A', 'X');
                CONTINUE WHEN (n + c::int + k) % 3 <> 0 AND n <> 1;
                i := i + 1;
                EXIT WHEN i > (SELECT capacity FROM gym_classes WHERE id = c) + CASE WHEN k = 0 THEN 2 ELSE 0 END;
                INSERT INTO class_bookings (gym_id, branch_id, class_id, member_id, class_date, status, created_at)
                SELECT v_gym, gc.branch_id, c, members[n], d,
                       CASE WHEN k < 0 THEN CASE WHEN random() < 0.85 THEN 'ATTENDED' ELSE 'NO_SHOW' END
                            WHEN i > gc.capacity THEN 'WAITLISTED' ELSE 'BOOKED' END,
                       (d - 2 + TIME '09:00') AT TIME ZONE ist
                FROM gym_classes gc WHERE gc.id = c;
            END LOOP;
        END LOOP;
    END LOOP;

    -- ── Announcements ───────────────────────────────────────────────────────────────────────
    INSERT INTO announcements (gym_id, branch_id, title, message, created_by, created_at, expires_at)
    VALUES (v_gym, NULL, 'Diwali offer: 15% off yearly plans', 'Renew or join on a yearly plan before the 30th and save 15%. Ask at the desk.',
            v_owner, v_now - INTERVAL '3 days', v_now + INTERVAL '18 days'),
           (v_gym, b1, 'New spin bikes have arrived', 'Six new spin bikes are on the first floor at Vijay Nagar. Book the Zumba and yoga classes in the app.',
            a1, v_now - INTERVAL '1 day', v_now + INTERVAL '10 days'),
           (v_gym, b2, 'Palasia closed on Sunday morning', 'Maintenance work: the Palasia branch opens at 2 pm this Sunday.',
            a2, v_now - INTERVAL '6 hours', v_now + INTERVAL '5 days');

    -- ── Enquiries and trials ────────────────────────────────────────────────────────────────
    INSERT INTO enquiries (gym_id, branch_id, name, phone, email, source, interest, status, next_follow_up, lost_reason,
                           trial_code, trial_start, trial_end, created_by, created_at, updated_at)
    VALUES (v_gym, b1, 'Kritika Saxena', '9000020001', 'kritika.s@example.com', 'INSTAGRAM', 'Weight loss, evening batch', 'TRIAL', today + 1, NULL,
            'TRFZ0001', today - 2, today + 4, a1, v_now - INTERVAL '4 days', v_now - INTERVAL '2 days'),
           (v_gym, b1, 'Sahil Arora', '9000020002', NULL, 'WALK_IN', 'Muscle gain', 'TRIAL', today, NULL,
            'TRFZ0002', today - 5, today + 1, a1, v_now - INTERVAL '6 days', v_now - INTERVAL '5 days'),
           (v_gym, b2, 'Megha Pandey', '9000020003', 'megha.p@example.com', 'WEBSITE', 'Yoga classes', 'TRIAL', today + 2, NULL,
            'TRFZ0003', today - 1, today + 5, a2, v_now - INTERVAL '2 days', v_now - INTERVAL '1 day'),
           (v_gym, b1, 'Arnav Jain', '9000020004', NULL, 'PHONE', 'Personal training', 'FOLLOW_UP', today, NULL,
            NULL, NULL, NULL, a1, v_now - INTERVAL '3 days', v_now - INTERVAL '1 day'),
           (v_gym, b2, 'Deepika Reddy', '9000020005', 'deepika.r@example.com', 'WHATSAPP', 'Zumba', 'NEW', today, NULL,
            NULL, NULL, NULL, a2, v_now - INTERVAL '5 hours', v_now - INTERVAL '5 hours'),
           (v_gym, b1, 'Rajat Sinha', '9000020006', NULL, 'REFERRAL', 'General fitness', 'NEW', today + 1, NULL,
            NULL, NULL, NULL, a1, v_now - INTERVAL '1 day', v_now - INTERVAL '1 day'),
           (v_gym, b1, 'Tanya Goyal', '9000020007', NULL, 'WALK_IN', 'Weight loss', 'LOST', NULL, 'Joined a gym closer to home',
            NULL, NULL, NULL, a1, v_now - INTERVAL '20 days', v_now - INTERVAL '12 days'),
           (v_gym, b2, 'Ankit Dubey', '9000020008', NULL, 'INSTAGRAM', 'Muscle gain', 'JOINED', NULL, NULL,
            NULL, NULL, NULL, a2, v_now - INTERVAL '35 days', v_now - INTERVAL '30 days');
    INSERT INTO trial_visits (gym_id, branch_id, enquiry_id, visit_date, check_in_at)
    SELECT v_gym, q.branch_id, q.id, q.trial_start + g, ((q.trial_start + g) + TIME '18:45') AT TIME ZONE ist
    FROM enquiries q CROSS JOIN generate_series(0, 2) g
    WHERE q.gym_id = v_gym AND q.status = 'TRIAL' AND q.trial_start + g < today AND g <> 1;
    INSERT INTO enquiry_notes (gym_id, enquiry_id, note, created_by, created_at)
    SELECT v_gym, q.id, x.note, q.created_by, q.created_at + INTERVAL '2 hours'
    FROM enquiries q JOIN (VALUES ('Kritika Saxena', 'Came with a friend. Interested in the quarterly plan.'),
                                  ('Sahil Arora', 'Asked about PT rates. Send the PT 12 package details.'),
                                  ('Arnav Jain', 'Called back: wants a trainer for 3 days a week.'),
                                  ('Tanya Goyal', 'Lives in Rau, too far for daily visits.')) x(name, note) ON x.name = q.name
    WHERE q.gym_id = v_gym;

    -- ── Expenses over three months ──────────────────────────────────────────────────────────
    FOR k IN 0..2 LOOP
        d := date_trunc('month', today)::date - (k || ' months')::interval;
        INSERT INTO expenses (gym_id, branch_id, expense_date, category, amount, note, created_by, created_at, updated_at)
        SELECT v_gym, x.branch, d + x.day, x.cat, x.amount, x.note, v_owner, v_now, v_now
        FROM (VALUES (b1, 1, 'RENT', 14000, 'Vijay Nagar rent'), (b2, 1, 'RENT', 11000, 'Palasia rent'),
                     (b1, 4, 'ELECTRICITY', 3200 + k * 150, 'MPEB bill'), (b2, 4, 'ELECTRICITY', 2600 + k * 120, 'MPEB bill'),
                     (b1, 12, 'MAINTENANCE', 1500, 'Treadmill service'),
                     (NULL::bigint, 15, 'MARKETING', 3000 - k * 500, 'Instagram ads'), (b2, 20, 'OTHER', 800, 'Cleaning supplies'))
             x(branch, day, cat, amount, note)
        WHERE d + x.day <= today;
    END LOOP;
    INSERT INTO expenses (gym_id, branch_id, expense_date, category, amount, note, created_by, created_at, updated_at)
    VALUES (v_gym, b1, today - 35, 'EQUIPMENT', 18000, 'Two spin bikes', v_owner, v_now, v_now);

    -- ── Notifications for staff and the demo member ─────────────────────────────────────────
    INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, is_read, sent_via, created_at)
    SELECT v_gym, u.branch_id, x.uid, 'NEW_REGISTRATION', 'New member request', u.full_name || ' wants to join. Review the request.',
           'REG:' || u.id || ':' || x.uid, FALSE, 'IN_APP', u.created_at
    FROM users u CROSS JOIN LATERAL (VALUES (v_owner), (CASE WHEN u.branch_id = b1 THEN a1 ELSE a2 END)) x(uid)
    WHERE u.gym_id = v_gym AND u.status = 'PENDING';
    INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, is_read, sent_via, created_at)
    VALUES (v_gym, b1, v_owner, 'ENQUIRY_ONLINE', 'New online enquiry', 'Megha Pandey asked about yoga classes from your gym page.',
            'ENQ:megha', FALSE, 'IN_APP', v_now - INTERVAL '2 days'),
           (v_gym, b1, a1, 'TRIAL_ENDED', 'Trial ended: Tanya Goyal', 'Tanya Goyal''s trial pass ended. Convert to member or follow up.',
            'TRIAL_ENDED:tanya', TRUE, 'IN_APP', v_now - INTERVAL '12 days'),
           (v_gym, b1, demo, 'MEMBERSHIP_EXPIRY', 'Your membership ends in 50 days', 'Renew in one tap from Me › Membership.',
            'EXPIRY:50', TRUE, 'IN_APP', v_now - INTERVAL '1 day'),
           (v_gym, b1, demo, 'BADGE_EARNED', 'New badge: 30-day streak', 'You logged 30 days in a row. Brilliant!',
            'BADGE:STREAK_30', TRUE, 'IN_APP', v_now - INTERVAL '20 days'),
           (v_gym, b1, demo, 'ANNOUNCEMENT', 'Diwali offer: 15% off yearly plans', 'Renew or join on a yearly plan before the 30th and save 15%.',
            'ANN:diwali', FALSE, 'IN_APP', v_now - INTERVAL '3 days'),
           (v_gym, b1, demo, 'CLASS_SPOT_CONFIRMED', 'You got a spot in Zumba', 'A spot opened up, so you are booked. See you there!',
            'CLASS:zumba', FALSE, 'IN_APP', v_now - INTERVAL '5 hours');
    INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, is_read, sent_via, created_at)
    SELECT v_gym, u.branch_id, u.id, 'MEMBERSHIP_EXPIRY', 'Your membership ends soon', 'Your membership ends on ' || to_char(mm2.end_date, 'DD Mon') || '. Renew to keep going.',
           'EXPIRY:' || mm2.id, FALSE, 'BOTH', v_now - INTERVAL '1 day'
    FROM users u JOIN member_memberships mm2 ON mm2.member_id = u.id AND mm2.status = 'ACTIVE' AND mm2.end_date BETWEEN today AND today + 7
    WHERE u.gym_id = v_gym;

    -- ── Pulsy chat for the demo member ──────────────────────────────────────────────────────
    INSERT INTO ai_messages (gym_id, branch_id, member_id, sender, content, created_at)
    VALUES (v_gym, b1, demo, 'MEMBER', 'Hi Pulsy! How was my week?', v_now - INTERVAL '2 days 3 hours'),
           (v_gym, b1, demo, 'BUDDY', 'Great week, Ananya! You came in 5 times and logged 4 workouts. Your upper body is getting lots of love, but legs got only one session. Try a leg day on Thursday?', v_now - INTERVAL '2 days 3 hours' + INTERVAL '4 seconds'),
           (v_gym, b1, demo, 'MEMBER', 'What should I eat after an evening workout?', v_now - INTERVAL '1 day 2 hours'),
           (v_gym, b1, demo, 'BUDDY', 'Go for protein with some carbs within an hour: paneer or egg bhurji with a roti, or curd with fruit. Keep it simple and drink 2 glasses of water.', v_now - INTERVAL '1 day 2 hours' + INTERVAL '5 seconds'),
           (v_gym, b1, demo, 'MEMBER', 'I slept only 6 hours yesterday', v_now - INTERVAL '3 hours'),
           (v_gym, b1, demo, 'BUDDY', 'That happens! Keep today''s workout light and aim for bed by 10:30 tonight. Your sleep average this week is still 7 hours, nice.', v_now - INTERVAL '3 hours' + INTERVAL '4 seconds');
    INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count, tokens_used)
    VALUES (v_gym, demo, today - 2, 1, 410), (v_gym, demo, today - 1, 1, 380), (v_gym, demo, today, 1, 350);
END
$seed$;

-- ── Pulsy's reports for the demo member (rules text): the last two weeks and last month ────────
-- The numbers are computed from the data above, like the daily job does.
DO $reports$
#variable_conflict use_column
DECLARE
    -- "now" for the data: pulseport.demo_now when the session sets it (screenshots at a chosen time), else the real time
    v_now TIMESTAMPTZ := COALESCE(NULLIF(current_setting('pulseport.demo_now', TRUE), '')::timestamptz, now());
    today DATE := (v_now AT TIME ZONE 'Asia/Kolkata')::date;
    ist CONSTANT TEXT := 'Asia/Kolkata';
    v_gym BIGINT; demo BIGINT; b1 BIGINT;
    p TEXT; s DATE; e DATE; ps DATE; days INT;
    visits INT; prev INT; sessions INT; minutes INT; effort NUMERIC; steps INT; goal_days INT; logged INT;
    sleep INT; water NUMERIC; mood NUMERIC; parts JSONB; missed JSONB; w0 NUMERIC; w1 NUMERIC;
    stats JSONB; content JSONB;
BEGIN
    SELECT id INTO v_gym FROM gyms WHERE gym_code = 'FITZ01';
    SELECT id, branch_id INTO demo, b1 FROM users WHERE email = 'member@fitzone.example';
    FOR p, s IN SELECT x.p, x.s FROM (VALUES
            ('WEEK', (date_trunc('week', today)::date - 7)),
            ('WEEK', (date_trunc('week', today)::date - 14)),
            ('MONTH', (date_trunc('month', today)::date - INTERVAL '1 month')::date)) x(p, s) LOOP
        e := CASE WHEN p = 'WEEK' THEN s + 6 ELSE (s + INTERVAL '1 month')::date - 1 END;
        ps := CASE WHEN p = 'WEEK' THEN s - 7 ELSE (s - INTERVAL '1 month')::date END;
        days := e - s + 1;
        SELECT COUNT(DISTINCT (check_in_at AT TIME ZONE ist)::date) INTO visits FROM attendance
            WHERE member_id = demo AND (check_in_at AT TIME ZONE ist)::date BETWEEN s AND e;
        SELECT COUNT(DISTINCT (check_in_at AT TIME ZONE ist)::date) INTO prev FROM attendance
            WHERE member_id = demo AND (check_in_at AT TIME ZONE ist)::date BETWEEN ps AND s - 1;
        SELECT COUNT(*), COALESCE(SUM(duration_minutes), 0), round(AVG(effort), 1) INTO sessions, minutes, effort
            FROM workout_logs WHERE member_id = demo AND log_date BETWEEN s AND e;
        SELECT round(AVG(steps)), COUNT(*) FILTER (WHERE steps >= 8000), COUNT(steps), round(AVG(sleep_minutes)),
               round(AVG(water_glasses), 1), round(AVG(mood), 1)
            INTO steps, goal_days, logged, sleep, water, mood
            FROM daily_health_logs WHERE member_id = demo AND log_date BETWEEN s AND e;
        SELECT COALESCE(jsonb_agg(jsonb_build_object('bodyPart', bp, 'sessions', cnt) ORDER BY bp), '[]') INTO parts
            FROM (SELECT b.body_part bp, COUNT(*) cnt FROM workout_logs w JOIN workout_log_body_parts b ON b.workout_log_id = w.id
                  WHERE w.member_id = demo AND w.log_date BETWEEN s AND e GROUP BY b.body_part) q;
        SELECT COALESCE(jsonb_agg(x ORDER BY x), '[]') INTO missed FROM unnest(ARRAY['CHEST','BACK','SHOULDERS','ARMS','LEGS','CORE']) x
            WHERE NOT EXISTS (SELECT 1 FROM workout_logs w JOIN workout_log_body_parts b ON b.workout_log_id = w.id
                              WHERE w.member_id = demo AND w.log_date BETWEEN s AND e AND b.body_part = x);
        SELECT weight_kg INTO w0 FROM weight_logs WHERE member_id = demo AND log_date <= s ORDER BY log_date DESC LIMIT 1;
        SELECT weight_kg INTO w1 FROM weight_logs WHERE member_id = demo AND log_date BETWEEN s AND e ORDER BY log_date DESC LIMIT 1;
        stats := jsonb_build_object('daysInPeriod', days, 'visitDays', visits, 'previousVisitDays', prev,
            'longestVisitStreak', LEAST(visits, CASE WHEN p = 'WEEK' THEN 3 ELSE 6 END), 'restDays', GREATEST(days - visits, 0),
            'steps', jsonb_build_object('avg', steps, 'goal', 8000, 'goalDays', goal_days, 'loggedDays', logged),
            'sleep', jsonb_build_object('avgMinutes', sleep, 'goalMinutes', 450, 'loggedDays', logged),
            'water', jsonb_build_object('avgGlasses', water, 'goal', 8, 'loggedDays', logged),
            'weight', jsonb_build_object('start', COALESCE(w0, w1), 'end', w1, 'change', CASE WHEN w1 IS NOT NULL THEN w1 - COALESCE(w0, w1) END),
            'mood', jsonb_build_object('avg', mood, 'loggedDays', logged),
            'workouts', jsonb_build_object('sessions', sessions, 'minutes', minutes, 'avgEffort', effort, 'parts', parts, 'missed', missed),
            'xp', jsonb_build_object('earned', visits * 50 + sessions * 40 + goal_days * 30 + logged * 15,
                                     'levelStart', CASE WHEN p = 'MONTH' THEN 6 ELSE 8 END, 'levelEnd', CASE WHEN p = 'MONTH' THEN 8 ELSE 8 END));
        content := jsonb_build_object(
            'wentWell', 'You came to the gym on ' || visits || ' days. You logged ' || sessions || ' workouts (' || minutes || ' minutes).',
            'mistakes', CASE WHEN missed @> '["LEGS"]' THEN 'You did not train legs. ' ELSE '' END
                        || CASE WHEN sleep < 405 THEN 'Sleep averaged ' || round(sleep / 60.0, 1) || ' hours, below your 7.5-hour goal.'
                                ELSE 'Water averaged ' || water || ' glasses of your 8.' END,
            'fixNext', CASE WHEN missed @> '["LEGS"]' THEN 'Next ' || lower(CASE WHEN p = 'WEEK' THEN 'week' ELSE 'month' END) || ', give legs a session.'
                            ELSE 'Next ' || CASE WHEN p = 'WEEK' THEN 'week' ELSE 'month' END || ', protect your sleep.' END,
            'actions', jsonb_build_array('Add one legs workout.', 'Go to bed 30 minutes earlier on 4 nights.', 'Drink a glass of water with every meal.'));
        INSERT INTO member_reports (gym_id, branch_id, member_id, period, period_start, period_end, language, source, stats, content,
                                    email_status, emailed_at, created_at)
        VALUES (v_gym, b1, demo, p, s, e, 'en', 'RULES', stats::text, content::text, 'SENT',
                ((e + 1) + TIME '06:05') AT TIME ZONE ist, ((e + 1) + TIME '06:00') AT TIME ZONE ist);
        INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key, is_read, sent_via, created_at)
        SELECT v_gym, b1, demo, 'REPORT_READY',
               CASE WHEN p = 'WEEK' THEN 'Your weekly report is ready' ELSE 'Your monthly report is ready' END,
               'Pulsy looked at your numbers: what went well and three things to do next.', 'REPORT:' || r.id,
               r.period_start < today - 10, 'IN_APP', r.created_at
        FROM member_reports r WHERE r.member_id = demo AND r.period = p AND r.period_start = s;
    END LOOP;
END
$reports$;

COMMIT;

SELECT 'Showcase data loaded: ' || (SELECT COUNT(*) FROM users WHERE gym_id = (SELECT id FROM gyms WHERE gym_code = 'FITZ01') AND role = 'MEMBER')
       || ' members, ' || (SELECT COUNT(*) FROM attendance) || ' visits, ' || (SELECT COUNT(*) FROM workout_logs) || ' workouts.' AS result;
