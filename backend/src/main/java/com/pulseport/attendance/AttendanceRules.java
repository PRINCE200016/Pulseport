package com.pulseport.attendance;

import java.time.Duration;
import java.time.Instant;

/**
 * The open-visit rule of M7.13 (D60): a visit without a check-out counts as "inside" only for
 * {@link #AUTO_OUT} after check-in. Punch in/out, the QR and desk check-ins, "inside now" and the
 * daily auto check-out all use it, so they always agree.
 */
public final class AttendanceRules {

    /** A compile-time constant: the auto check-out query uses it too. */
    public static final int AUTO_OUT_MINUTES = 180;
    public static final Duration AUTO_OUT = Duration.ofMinutes(AUTO_OUT_MINUTES);

    private AttendanceRules() {}

    /** Visits that started after this instant and have no check-out are open at {@code now}. */
    public static Instant openSince(Instant now) {
        return now.minus(AUTO_OUT);
    }

    /** Open: no check-out and checked in less than 180 minutes before {@code now}. */
    public static boolean isOpen(Instant checkInAt, Instant checkOutAt, Instant now) {
        return checkOutAt == null && checkInAt.isAfter(openSince(now));
    }
}
