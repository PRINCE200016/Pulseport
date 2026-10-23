package com.pulseport.membership;

import java.time.LocalDate;
import java.util.List;

/** Moves membership dates when days are added to one membership (freezes M7.4, referral rewards M7.8). */
public final class MembershipShift {

    private MembershipShift() {}

    /**
     * Moves the target's end date and every later membership in {@code active} by {@code days}
     * (negative to move back), so later memberships keep following on. The caller saves them.
     */
    public static void shift(List<MemberMembership> active, MemberMembership target, int days) {
        LocalDate targetEnd = target.getEndDate();
        for (MemberMembership m : active) {
            if (m.getId().equals(target.getId())) {
                m.setEndDate(m.getEndDate().plusDays(days));
            } else if (m.getStartDate().isAfter(targetEnd)) {
                m.setStartDate(m.getStartDate().plusDays(days));
                m.setEndDate(m.getEndDate().plusDays(days));
            }
        }
    }
}
