package com.pulseport.common;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Calendar dates for platform-wide business rules (subscriptions, renewals). Timestamps are stored
 * in UTC, but "today" for a subscription follows the platform's home time zone (spec 7.1).
 */
public final class PlatformTime {

    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private PlatformTime() {}

    public static LocalDate today(Clock clock) {
        return LocalDate.now(clock.withZone(ZONE));
    }
}
