package com.pulseport.support;

import com.pulseport.auth.User;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

/**
 * Writes at least one row into every tenant table for a member (M6.2 tests), with plain SQL so the
 * rows exist exactly as stored: profile, plan, membership, logs with sleep times, workout, weight,
 * badge, visit, announcement, notification, Buddy chat, usage, recap, transfer, deletion request,
 * gym subscription, sessions, set-password link and a password-reset code.
 */
public final class TenantDataSeeder {

    public static final String SECRET_HASH_MARKER = "secret-hash-";

    private TenantDataSeeder() {}

    /** Seeds the member's own data plus gym-level rows (plan, subscription, announcement). */
    public static void seedMember(JdbcTemplate jdbc, User member, Long otherBranchId) {
        Long gymId = member.getGymId();
        Long branchId = member.getBranchId();
        Long id = member.getId();
        LocalDate today = LocalDate.now();
        Instant now = Instant.now();

        jdbc.update("INSERT INTO member_profiles (user_id, gym_id, branch_id, gender, height_cm, emergency_contact, "
                + "health_data_consent, consent_at, ai_buddy_enabled, ai_consent_at, current_streak) "
                + "VALUES (?, ?, ?, 'FEMALE', 165.0, '9811111111', true, now(), true, now(), 4) ON CONFLICT (user_id) DO NOTHING",
                id, gymId, branchId);
        Long planId = jdbc.queryForObject("INSERT INTO membership_plans (gym_id, access_type, name, duration_days, price) "
                + "VALUES (?, 'ALL_BRANCHES', ?, 30, 1000) RETURNING id", Long.class, gymId, "Plan " + UUID.randomUUID());
        jdbc.update("INSERT INTO member_memberships (gym_id, branch_id, member_id, plan_id, start_date, end_date, amount) "
                + "VALUES (?, ?, ?, ?, ?, ?, 1500.00)", gymId, branchId, id, planId, Date.valueOf(today.minusDays(5)),
                Date.valueOf(today.plusDays(25)));
        jdbc.update("INSERT INTO daily_health_logs (gym_id, branch_id, member_id, log_date, steps, sleep_start, sleep_end, "
                + "sleep_minutes, water_glasses) VALUES (?, ?, ?, ?, 7000, ?, ?, 420, 6)", gymId, branchId, id,
                Date.valueOf(today), Timestamp.from(now.minus(10, ChronoUnit.HOURS)), Timestamp.from(now.minus(3, ChronoUnit.HOURS)));
        Long workoutType = jdbc.queryForObject("SELECT MIN(id) FROM workout_types", Long.class);
        jdbc.update("INSERT INTO workout_logs (gym_id, branch_id, member_id, log_date, workout_type_id, duration_minutes, "
                + "calories_burned) VALUES (?, ?, ?, ?, ?, 30, 200)", gymId, branchId, id, Date.valueOf(today), workoutType);
        jdbc.update("INSERT INTO weight_logs (gym_id, branch_id, member_id, log_date, weight_kg) VALUES (?, ?, ?, ?, 62.5)",
                gymId, branchId, id, Date.valueOf(today));
        jdbc.update("INSERT INTO member_badges (gym_id, member_id, badge_code) VALUES (?, ?, 'FIRST_LOG')", gymId, id);
        jdbc.update("INSERT INTO attendance (gym_id, branch_id, member_id, check_in_at) VALUES (?, ?, ?, now())",
                gymId, branchId, id);
        jdbc.update("INSERT INTO announcements (gym_id, branch_id, title, message, expires_at) "
                + "VALUES (?, ?, 'Holiday', 'Closed on Monday', now() + interval '3 days')", gymId, branchId);
        jdbc.update("INSERT INTO notifications (gym_id, branch_id, user_id, type, title, message, ref_key) "
                + "VALUES (?, ?, ?, 'BADGE_EARNED', 'Badge', 'First log', ?)", gymId, branchId, id, "seed:" + UUID.randomUUID());
        jdbc.update("INSERT INTO ai_messages (gym_id, branch_id, member_id, sender, content) VALUES (?, ?, ?, 'MEMBER', 'hi')",
                gymId, branchId, id);
        jdbc.update("INSERT INTO ai_usage_daily (gym_id, member_id, usage_date, request_count) VALUES (?, ?, ?, 1)",
                gymId, id, Date.valueOf(today));
        jdbc.update("INSERT INTO ai_weekly_recaps (gym_id, member_id, week_start, content) VALUES (?, ?, ?, 'Good week')",
                gymId, id, Date.valueOf(today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))));
        if (otherBranchId != null) {
            jdbc.update("INSERT INTO member_branch_transfers (gym_id, member_id, from_branch_id, to_branch_id, reason) "
                    + "VALUES (?, ?, ?, ?, 'Moved')", gymId, id, otherBranchId, branchId);
        }
        jdbc.update("INSERT INTO refresh_tokens (user_id, token_hash, expires_at) VALUES (?, ?, now() + interval '1 day')",
                id, SECRET_HASH_MARKER + UUID.randomUUID());
        jdbc.update("INSERT INTO set_password_tokens (user_id, token_hash, expires_at) VALUES (?, ?, now() + interval '1 day')",
                id, SECRET_HASH_MARKER + UUID.randomUUID());
        jdbc.update("INSERT INTO password_reset_otps (email, otp_hash, expires_at) VALUES (?, ?, now() + interval '1 hour')",
                member.getEmail(), SECRET_HASH_MARKER + UUID.randomUUID());
    }

    /** Gym-level rows that no member owns: a subscription and a processed deletion request. */
    public static void seedGym(JdbcTemplate jdbc, Long gymId, User member) {
        Long subscriptionPlan = jdbc.queryForObject("INSERT INTO subscription_plans (name, billing_cycle, price) "
                + "VALUES (?, 'MONTHLY', 999) RETURNING id", Long.class, "Seed " + UUID.randomUUID());
        LocalDate today = LocalDate.now();
        jdbc.update("INSERT INTO gym_subscriptions (gym_id, plan_id, start_date, end_date, grace_end_date, amount_paid) "
                + "VALUES (?, ?, ?, ?, ?, 999)", gymId, subscriptionPlan, Date.valueOf(today.minusDays(40)),
                Date.valueOf(today.minusDays(10)), Date.valueOf(today.minusDays(3)));
        jdbc.update("INSERT INTO account_deletion_requests (gym_id, member_id, status, processed_at) "
                + "VALUES (?, ?, 'REJECTED', now())", gymId, member.getId());
    }
}
