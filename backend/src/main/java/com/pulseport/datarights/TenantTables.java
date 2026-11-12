package com.pulseport.datarights;

import java.util.List;
import java.util.Set;

/**
 * Every table that holds a gym's rows (M6.2). One list drives both the gym data export and the
 * hard delete, and a test compares it with the database catalogue, so a new tenant table cannot be
 * forgotten. audit_logs is deliberately not listed: the audit trail is kept indefinitely (spec 7.8).
 *
 * <p>The order is the delete order: rows that reference other tenant rows come first, users and
 * then branches last (users.branch_id and several branch_id columns have no ON DELETE CASCADE).
 * Tables that hang only off users (refresh_tokens, set_password_tokens) go with their user rows.</p>
 */
public final class TenantTables {

    private TenantTables() {}

    /**
     * @param name table name
     * @param key  single-column primary key, used for keyset paging and batched deletes
     */
    public record TenantTable(String name, String key) {}

    public static final List<TenantTable> DELETE_ORDER = List.of(
            new TenantTable("ai_messages", "id"),
            new TenantTable("ai_usage_daily", "id"),
            new TenantTable("ai_weekly_recaps", "id"),
            // Pulsy's member reports (D97): reference users and branches
            new TenantTable("member_reports", "id"),
            // Staff Pulsy (M6.5): the gym staff's chats and usage; staff_ai_consents has no gym_id and goes with users
            new TenantTable("staff_ai_messages", "id"),
            new TenantTable("staff_ai_usage_daily", "id"),
            new TenantTable("member_badges", "id"),
            new TenantTable("notifications", "id"),
            new TenantTable("attendance", "id"),
            new TenantTable("announcements", "id"),
            // WhatsApp reminders (M7.11): reference users and branches
            new TenantTable("whatsapp_sends", "id"),
            new TenantTable("whatsapp_templates", "id"),
            // Enquiries (M7.2): notes first; enquiries.member_id references users
            new TenantTable("trial_visits", "id"),
            new TenantTable("enquiry_notes", "id"),
            new TenantTable("enquiries", "id"),
            new TenantTable("daily_health_logs", "id"),
            new TenantTable("workout_logs", "id"),
            new TenantTable("weight_logs", "id"),
            new TenantTable("member_branch_transfers", "id"),
            new TenantTable("account_deletion_requests", "id"),
            // Health sync phones (M7.12)
            new TenantTable("health_sync_devices", "id"),
            // Referrals (M7.8): reference members and memberships
            new TenantTable("member_referrals", "id"),
            // Workout and diet plans (M7.7)
            new TenantTable("workout_completions", "id"),
            new TenantTable("member_plans", "id"),
            new TenantTable("plan_templates", "id"),
            // Classes (M7.6): bookings first; classes reference trainers
            new TenantTable("class_bookings", "id"),
            new TenantTable("gym_classes", "id"),
            // Staff attendance (M7.9): days first; staff_members reference trainers and users
            new TenantTable("staff_attendance", "id"),
            new TenantTable("staff_members", "id"),
            // Freeze PT shifts (Round 1 #5): reference freezes and sold PT packages
            new TenantTable("membership_freeze_pt_shifts", "id"),
            // Personal training (M7.5): sessions, then sold packages, before memberships, users and branches
            new TenantTable("pt_sessions", "id"),
            new TenantTable("member_pt_packages", "id"),
            new TenantTable("pt_packages", "id"),
            new TenantTable("trainers", "id"),
            // Expenses (D83): reference branches and users
            new TenantTable("expenses", "id"),
            new TenantTable("membership_freezes", "id"),
            new TenantTable("member_memberships", "id"),
            new TenantTable("membership_plans", "id"),
            new TenantTable("member_profiles", "user_id"),
            new TenantTable("gym_subscriptions", "id"),
            // Gym welcome page (W1); the photo images go with the GymPurged event
            new TenantTable("gym_photos", "id"),
            new TenantTable("gym_pages", "gym_id"),
            new TenantTable("users", "id"),
            new TenantTable("branches", "id"));

    /** Tables with a gym_id column that are intentionally kept after a gym is deleted. */
    public static final Set<String> KEPT = Set.of("audit_logs");

    /**
     * Columns never written to an export: password hashes and the fixed branch QR secret. Token
     * tables (refresh, set-password, OTP) are not exported at all.
     */
    public static final Set<String> SECRET_COLUMNS = Set.of("password_hash", "member_qr_token");

    /** Export order: the gym's structure first, activity last. */
    public static List<TenantTable> exportOrder() {
        return DELETE_ORDER.reversed();
    }
}
