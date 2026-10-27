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

    /**
     * Punch-in geofence (D69): a location reported less precisely than this cannot prove the member is
     * at the gym, so it counts as no location (LOCATION_REQUIRED, the app offers the QR scan).
     */
    public static final int GEOFENCE_MAX_ACCURACY_M = 100;

    private static final double EARTH_RADIUS_M = 6_371_000;

    private AttendanceRules() {}

    /** Great-circle (haversine) distance in metres. */
    public static double distanceMetres(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** Visits that started after this instant and have no check-out are open at {@code now}. */
    public static Instant openSince(Instant now) {
        return now.minus(AUTO_OUT);
    }

    /** Open: no check-out and checked in less than 180 minutes before {@code now}. */
    public static boolean isOpen(Instant checkInAt, Instant checkOutAt, Instant now) {
        return checkOutAt == null && checkInAt.isAfter(openSince(now));
    }
}
