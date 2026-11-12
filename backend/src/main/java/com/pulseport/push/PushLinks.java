package com.pulseport.push;

import com.pulseport.notification.NotificationType;
import com.pulseport.security.Role;

import java.util.EnumSet;
import java.util.Set;

/** Which notification types are pushed, and the in-app path each opens (D85, the frontend routes). */
public final class PushLinks {

    /** Renewal reminders, class bookings, plan assigned, approvals and member reports (D97). */
    public static final Set<NotificationType> PUSHED = EnumSet.of(
            NotificationType.MEMBERSHIP_EXPIRY, NotificationType.MEMBERSHIP_EXPIRED,
            NotificationType.CLASS_SPOT_CONFIRMED, NotificationType.CLASS_BOOKING_CANCELLED,
            NotificationType.PLAN_ASSIGNED, NotificationType.REPORT_READY,
            NotificationType.MEMBER_APPROVED, NotificationType.NEW_REGISTRATION, NotificationType.GYM_APPROVED);

    private PushLinks() {}

    public static String link(NotificationType type, Role role) {
        return switch (type) {
            case MEMBERSHIP_EXPIRY, MEMBERSHIP_EXPIRED -> "/app/me/membership";
            case CLASS_SPOT_CONFIRMED, CLASS_BOOKING_CANCELLED -> "/app/classes";
            case PLAN_ASSIGNED -> "/app/plan";
            case REPORT_READY -> "/app/me/reports";
            case MEMBER_APPROVED -> "/app";
            case NEW_REGISTRATION -> role == Role.BRANCH_ADMIN ? "/branch/approvals" : "/owner/approvals";
            case GYM_APPROVED -> "/owner";
            default -> home(role);
        };
    }

    private static String home(Role role) {
        if (role == Role.MEMBER) return "/app";
        if (role == Role.BRANCH_ADMIN) return "/branch";
        if (role == Role.PLATFORM_ADMIN) return "/platform";
        return "/owner";
    }
}
