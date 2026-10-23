package com.pulseport.classes.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Classes and slot booking (M7.6). */
public final class ClassDtos {

    private ClassDtos() {}

    @Schema(name = "GymClassRequest")
    public record ClassRequest(
            Long branchId,
            @NotBlank(message = "Name is required") @Size(max = 80, message = "Name can be at most 80 characters") String name,
            Long trainerId,
            @NotNull(message = "Day is required") @Min(value = 1, message = "Day is 1 (Monday) to 7 (Sunday)")
            @Max(value = 7, message = "Day is 1 (Monday) to 7 (Sunday)") Integer dayOfWeek,
            @NotNull(message = "Start time is required") @Schema(type = "string", example = "18:30") LocalTime startTime,
            @NotNull(message = "Duration is required") @Min(value = 15, message = "15 to 240 minutes")
            @Max(value = 240, message = "15 to 240 minutes") Integer durationMinutes,
            @NotNull(message = "Capacity is required") @Min(value = 1, message = "1 to 200 people")
            @Max(value = 200, message = "1 to 200 people") Integer capacity,
            Boolean active
    ) {}

    @Schema(name = "GymClassDto")
    public record ClassDto(Long id, Long branchId, String branchName, String name, Long trainerId, String trainerName, int dayOfWeek,
                           @Schema(type = "string", example = "18:30") LocalTime startTime, int durationMinutes, int capacity,
                           boolean active) {}

    /**
     * One dated occurrence of a class. myBookingId and myStatus are filled for the member's own view;
     * canCancel says whether the cancel cut-off has not passed yet.
     */
    @Schema(name = "ClassOccurrenceDto")
    public record OccurrenceDto(Long classId, String name, Long branchId, String branchName, String trainerName, LocalDate date,
                                @Schema(type = "string", example = "18:30") LocalTime startTime, int durationMinutes, int capacity,
                                int booked, int waitlisted, Long myBookingId, String myStatus, boolean canCancel) {}

    @Schema(name = "ClassBookingDto")
    public record BookingDto(Long id, Long gymId, Long classId, String className, Long memberId, String memberName, String memberCode,
                             LocalDate date, String status, int waitlistPosition) {}

    @Schema(name = "ClassRosterDto")
    public record RosterDto(OccurrenceDto occurrence, List<BookingDto> bookings) {}

    @Schema(name = "BookClassRequest")
    public record BookRequest(@NotNull(message = "Date is required") LocalDate date) {}

    /** PATCH /manage/class-bookings/{id}: ATTENDED or NO_SHOW (or BOOKED to undo). */
    @Schema(name = "ClassAttendanceRequest")
    public record AttendanceRequest(@NotNull(message = "Status is required") String status) {}
}
