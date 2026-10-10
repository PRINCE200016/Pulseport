package com.pulseport.platform.dto;

import com.pulseport.gym.GymStatus;
import com.pulseport.gym.RenewalDueRow;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** A gym whose paid coverage ends soon. daysLeft is negative once the end date has passed (grace). */
public record RenewalDueDto(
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
        LocalDate graceEndDate,
        long daysLeft
) {
    public static RenewalDueDto of(RenewalDueRow row, LocalDate today) {
        return new RenewalDueDto(row.gymId(), row.gymCode(), row.gymName(), row.ownerName(), row.email(),
                row.phone(), row.gymStatus(), row.planId(), row.planName(), row.endDate(), row.graceEndDate(),
                ChronoUnit.DAYS.between(today, row.endDate()));
    }
}
