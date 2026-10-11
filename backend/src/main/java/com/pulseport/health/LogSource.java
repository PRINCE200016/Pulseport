package com.pulseport.health;

/** Where a health value came from; MOBILE_APP and WEARABLE are reserved for future sync (spec 7.6). */
public enum LogSource {
    MANUAL,
    BUDDY,
    MOBILE_APP,
    WEARABLE
}
