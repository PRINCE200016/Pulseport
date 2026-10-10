package com.pulseport.platform.dto;

import java.time.Instant;

/** Platform settings as seen by the Platform Admin, including the URL encoded in the registration QR. */
public record PlatformSettingsDto(
        int gracePeriodDays,
        int deletionRetentionDays,
        int chatRetentionDays,
        String registrationUrl,
        Instant updatedAt
) {}
