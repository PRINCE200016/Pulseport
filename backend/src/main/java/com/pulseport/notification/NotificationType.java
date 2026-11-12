package com.pulseport.notification;

/** Notification types (spec Appendix C). Some are emitted only from later phases. */
public enum NotificationType {
    GYM_APPROVED,
    GYM_REJECTED,
    GYM_SUBSCRIPTION_EXPIRY,
    GYM_STATUS_CHANGED,
    NEW_REGISTRATION,
    MEMBER_APPROVED,
    MEMBER_REJECTED,
    MEMBERSHIP_EXPIRY,
    MEMBERSHIP_EXPIRED,
    INACTIVITY_NUDGE,
    LOG_REMINDER,
    ANNOUNCEMENT,
    BADGE_EARNED,
    WEEKLY_RECAP_READY,
    ACCOUNT_DELETION_REQUESTED,
    ACCOUNT_DELETION_REJECTED,
    /** A waitlisted member got a class spot (M7.6). */
    CLASS_SPOT_CONFIRMED,
    /** A referred friend was approved and the referrer earned bonus days (M7.8). */
    REFERRAL_REWARD,
    /** Class bookings inside a freeze were cancelled (Round 1 #5, D67). */
    CLASS_BOOKING_CANCELLED,
    /** A trial pass ended: staff are asked to convert the guest (D76). */
    TRIAL_ENDED,
    /** An enquiry came in from the public gym page (D79). */
    ENQUIRY_ONLINE,
    /** A workout or diet plan was assigned to the member (D85). */
    PLAN_ASSIGNED,
    /** Pulsy's weekly or monthly report of the member is ready (D97). */
    REPORT_READY
}
