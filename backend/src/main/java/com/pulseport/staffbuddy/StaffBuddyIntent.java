package com.pulseport.staffbuddy;

import com.pulseport.security.Role;

import java.util.EnumSet;
import java.util.Set;

/** Quick questions answered from templates over the computed figures: no AI call, no quota (D38). */
public enum StaffBuddyIntent {
    /** "What should I do today?" */
    TODAY(Role.PLATFORM_ADMIN, Role.GYM_OWNER, Role.BRANCH_ADMIN),
    /** "How are my branches doing?" (owner, whole gym) */
    BRANCHES(Role.GYM_OWNER),
    /** "Who needs a call?" */
    CALL_LIST(Role.GYM_OWNER, Role.BRANCH_ADMIN),
    /** "Which gyms need attention?" */
    GYMS_ATTENTION(Role.PLATFORM_ADMIN),
    /** "How is revenue?" */
    REVENUE(Role.PLATFORM_ADMIN);

    private final Set<Role> roles;

    StaffBuddyIntent(Role first, Role... more) {
        this.roles = EnumSet.of(first, more);
    }

    public boolean allowedFor(Role role) {
        return roles.contains(role);
    }
}
