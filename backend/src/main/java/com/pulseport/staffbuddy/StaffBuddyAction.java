package com.pulseport.staffbuddy;

import com.pulseport.security.Role;

import java.util.EnumSet;
import java.util.Set;

/**
 * The screens Staff Pulsy may point to, per role (D38). The AI can only pick from the caller's set; the
 * app turns each into a button with its route. Pulsy never performs an action itself.
 */
public enum StaffBuddyAction {
    // Platform Admin
    GYM_REQUESTS(Role.PLATFORM_ADMIN),
    PLATFORM_RENEWALS(Role.PLATFORM_ADMIN),
    GRACE_GYMS(Role.PLATFORM_ADMIN),
    BLOCKED_GYMS(Role.PLATFORM_ADMIN),
    INACTIVE_GYMS(Role.PLATFORM_ADMIN),
    AI_USAGE(Role.PLATFORM_ADMIN),
    // Gym Owner and Branch Admin
    APPROVALS(Role.GYM_OWNER, Role.BRANCH_ADMIN),
    RENEWALS(Role.GYM_OWNER, Role.BRANCH_ADMIN),
    INACTIVE_MEMBERS(Role.GYM_OWNER, Role.BRANCH_ADMIN),
    MEMBERS(Role.GYM_OWNER, Role.BRANCH_ADMIN),
    NEW_ANNOUNCEMENT(Role.GYM_OWNER, Role.BRANCH_ADMIN),
    ATTENDANCE(Role.GYM_OWNER, Role.BRANCH_ADMIN),
    // Gym Owner only
    REPORTS(Role.GYM_OWNER),
    BRANCHES(Role.GYM_OWNER),
    TRANSFERS(Role.GYM_OWNER);

    private final Set<Role> roles;

    StaffBuddyAction(Role first, Role... more) {
        this.roles = EnumSet.of(first, more);
    }

    public boolean allowedFor(Role role) {
        return roles.contains(role);
    }

    public static Set<StaffBuddyAction> forRole(Role role) {
        Set<StaffBuddyAction> set = EnumSet.noneOf(StaffBuddyAction.class);
        for (StaffBuddyAction action : values()) {
            if (action.allowedFor(role)) {
                set.add(action);
            }
        }
        return set;
    }
}
