package com.pulseport.membership.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;

/** Membership freeze requests and responses (M7.4). */
public final class FreezeDtos {

    private FreezeDtos() {}

    /** POST /manage/members/{id}/freeze. startDate defaults to today and is at most 30 days ahead. */
    @Schema(name = "FreezeRequest")
    public record FreezeRequest(
            LocalDate startDate,
            @NotNull(message = "Days are required") @Min(value = 7, message = "A freeze is 7 to 90 days")
            @Max(value = 90, message = "A freeze is 7 to 90 days") Integer days,
            @NotBlank(message = "Reason is required") @Size(max = 200, message = "Reason can be at most 200 characters") String reason
    ) {}

    /**
     * @param state         PLANNED, RUNNING or ENDED (relative to today in the gym's time zone)
     * @param membershipEnd the frozen membership's end date after the freeze
     */
    @Schema(name = "FreezeDto")
    public record FreezeDto(Long id, Long gymId, Long memberId, Long membershipId, LocalDate startDate, LocalDate endDate, int days,
                            int daysReturned, String reason, LocalDate endedEarlyOn, String state, LocalDate membershipEnd,
                            String createdByName, Instant createdAt) {}
}
