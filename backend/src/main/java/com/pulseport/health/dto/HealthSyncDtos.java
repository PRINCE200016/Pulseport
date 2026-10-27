package com.pulseport.health.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** Health sync from the Android app (M7.12, D49, D55). */
public final class HealthSyncDtos {

    private HealthSyncDtos() {}

    public enum Source { HEALTH_CONNECT }

    /** Up to 10 days; days outside the 7-day edit window (D18) are skipped. */
    @Schema(name = "HealthSyncRequest")
    public record SyncRequest(
            @NotNull(message = "Source is required") Source source,
            @NotEmpty(message = "Send at least one day") @Size(max = 10, message = "At most 10 days") List<@Valid @NotNull SyncDay> days) {}

    /** One day's totals as the phone reports them; every value is optional. */
    @Schema(name = "HealthSyncDay")
    public record SyncDay(
            @NotNull(message = "Date is required") LocalDate date,
            @Min(0) @Max(100000) Integer steps,
            OffsetDateTime sleepStart,
            OffsetDateTime sleepEnd,
            @Min(0) @Max(1440) Integer sleepMinutes,
            @Min(20) @Max(250) Integer restingHeartRate,
            @Min(0) @Max(20000) Integer activeCalories,
            @DecimalMin("20.0") @DecimalMax("300.0") BigDecimal weightKg,
            @Size(max = 20) List<@Valid @NotNull SyncExercise> exercises) {}

    /** An exercise session; id is the Health Connect record id, type its exercise type name (e.g. RUNNING). */
    @Schema(name = "HealthSyncExercise")
    public record SyncExercise(
            @NotBlank @Size(max = 100) String id,
            @Size(max = 60) String type,
            @NotNull OffsetDateTime start,
            @NotNull OffsetDateTime end) {}

    /**
     * keptManual (D74): the days and fields where the phone had a different value but the member's own
     * entry was kept (the phone never overwrites what the member typed); empty when none. Not stored.
     */
    @Schema(name = "HealthSyncResultDto")
    public record SyncResult(int daysApplied, int daysSkipped, int stepsUpdated, int sleepUpdated, int weightsUpdated,
                             int workoutsAdded, Instant lastSyncAt, List<KeptManual> keptManual) {}

    public enum KeptField { STEPS, SLEEP, WEIGHT }

    @Schema(name = "HealthSyncKeptManual")
    public record KeptManual(LocalDate date, KeptField field) {}

    /** available: the gym's plan has HEALTH_SYNC; enabled: a phone is set up to sync. */
    @Schema(name = "HealthSyncStatusDto")
    public record StatusDto(boolean available, boolean enabled, String deviceName, Instant lastSyncAt) {}

    @Schema(name = "HealthSyncDeviceRequest")
    public record DeviceRequest(@Size(max = 80, message = "At most 80 characters") String deviceName) {}

    /** The token is shown once; the phone keeps it and sends it as X-Device-Token. */
    @Schema(name = "HealthSyncDeviceDto")
    public record DeviceDto(String token, StatusDto status) {}
}
