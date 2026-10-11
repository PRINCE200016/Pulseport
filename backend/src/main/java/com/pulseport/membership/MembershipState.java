package com.pulseport.membership;

/**
 * A member's coverage today, derived from their ACTIVE memberships (never stored).
 * <ul>
 *   <li>ACTIVE: a membership covers today and paid-up coverage lasts at least another 7 days;</li>
 *   <li>EXPIRING: a membership covers today but paid-up coverage ends within 7 days (not renewed);</li>
 *   <li>EXPIRED: no membership covers today.</li>
 * </ul>
 */
public enum MembershipState {
    ACTIVE,
    EXPIRING,
    EXPIRED;

    /** Days before the end of coverage from which a member counts as EXPIRING. */
    public static final int EXPIRING_WITHIN_DAYS = 7;
}
