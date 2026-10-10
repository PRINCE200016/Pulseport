package com.pulseport.gym;

import java.time.LocalDate;

/** Query row for the Platform Admin renewals-due list: a gym and its latest subscription period. */
public record RenewalDueRow(
        Long gymId,
        String gymCode,
        String gymName,
        String ownerName,
        String email,
        String phone,
        GymStatus gymStatus,
        Long planId,
        String planName,
        LocalDate endDate,
        LocalDate graceEndDate
) {}
