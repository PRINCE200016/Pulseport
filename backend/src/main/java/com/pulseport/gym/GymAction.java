package com.pulseport.gym;

import java.util.EnumSet;
import java.util.Set;

import static com.pulseport.gym.GymStatus.*;

/**
 * Every allowed gym status change (master plan M1.3a, spec 4.6). Anything not listed here is
 * rejected with INVALID_STATUS_TRANSITION. Each action also defines its audit action code.
 */
public enum GymAction {

    APPROVE(ACTIVE, "GYM_APPROVED", EnumSet.of(PENDING), false, false),
    REJECT(REJECTED, "GYM_REJECTED", EnumSet.of(PENDING), true, false),
    HOLD(ON_HOLD, "GYM_ON_HOLD", EnumSet.of(ACTIVE, GRACE), true, false),
    BLOCK(BLOCKED, "GYM_BLOCKED", EnumSet.of(ACTIVE, GRACE, ON_HOLD), true, false),
    /** Manual activation when the gym still has paid coverage today. */
    ACTIVATE(ACTIVE, "GYM_ACTIVATED", EnumSet.of(GRACE, ON_HOLD, BLOCKED), false, false),
    /** Manual activation of a held or blocked gym whose coverage has ended but whose grace period has not. */
    ACTIVATE_IN_GRACE(GRACE, "GYM_ACTIVATED", EnumSet.of(ON_HOLD, BLOCKED), false, false),
    /** Subscription renewal recorded while the gym is not ACTIVE. */
    RENEW(ACTIVE, "GYM_RENEWED", EnumSet.of(GRACE, ON_HOLD, BLOCKED), false, false),
    /** Daily job: subscription ended. */
    START_GRACE(GRACE, "GYM_GRACE_STARTED", EnumSet.of(ACTIVE), false, true),
    /** Daily job: grace period ended without renewal. */
    END_GRACE(BLOCKED, "GYM_AUTO_BLOCKED", EnumSet.of(GRACE), false, true),
    SCHEDULE_DELETION(DELETION_SCHEDULED, "GYM_DELETION_SCHEDULED", EnumSet.of(BLOCKED), false, false),
    CANCEL_DELETION(BLOCKED, "GYM_DELETION_CANCELLED", EnumSet.of(DELETION_SCHEDULED), false, false),
    DELETE(DELETED, "GYM_DELETED", EnumSet.of(DELETION_SCHEDULED), false, false);

    private final GymStatus target;
    private final String auditAction;
    private final Set<GymStatus> allowedFrom;
    private final boolean reasonRequired;
    private final boolean systemOnly;

    GymAction(GymStatus target, String auditAction, Set<GymStatus> allowedFrom,
              boolean reasonRequired, boolean systemOnly) {
        this.target = target;
        this.auditAction = auditAction;
        this.allowedFrom = allowedFrom;
        this.reasonRequired = reasonRequired;
        this.systemOnly = systemOnly;
    }

    public GymStatus target() {
        return target;
    }

    public String auditAction() {
        return auditAction;
    }

    public boolean isAllowedFrom(GymStatus current) {
        return allowedFrom.contains(current);
    }

    public boolean reasonRequired() {
        return reasonRequired;
    }

    /** Only the daily job (no authenticated user) may perform this action. */
    public boolean systemOnly() {
        return systemOnly;
    }
}
