package com.pulseport.attendance;

/**
 * How a visit was recorded: by staff at the desk, by the member scanning the check-in QR (M7.3), or
 * with the punch-in button in the app (M7.13, D60).
 */
public enum AttendanceMethod {
    STAFF, SELF, APP
}
