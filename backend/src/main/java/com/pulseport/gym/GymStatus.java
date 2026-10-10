package com.pulseport.gym;

/** Gym lifecycle status (spec 4.6, master plan D2). Stored as VARCHAR with a CHECK constraint. */
public enum GymStatus {
    PENDING,
    ACTIVE,
    REJECTED,
    GRACE,
    ON_HOLD,
    BLOCKED,
    DELETION_SCHEDULED,
    DELETED
}
