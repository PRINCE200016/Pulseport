package com.pulseport.staffattendance.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** Staff attendance and payroll requests and responses (M7.9). */
public final class StaffDtos {

    private StaffDtos() {}

    /** POST/PUT /owner/staff-members. userId links a branch admin, trainerId a trainer, of the same branch. */
    @Schema(name = "StaffMemberRequest")
    public record StaffMemberRequest(
            Long branchId,
            @NotBlank(message = "Choose a type")
            @Pattern(regexp = "BRANCH_ADMIN|TRAINER|RECEPTION|CLEANING|OTHER", message = "Choose a type") String staffType,
            Long userId,
            Long trainerId,
            @NotBlank(message = "Name is required") @Size(max = 100, message = "Name can be at most 100 characters") String name,
            @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = "^$|" + ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
            @NotNull(message = "Salary is required") @DecimalMin(value = "0.00", message = "Salary cannot be negative")
            @Digits(integer = 8, fraction = 2, message = "Salary must have at most 8 digits and 2 decimals") BigDecimal monthlySalary,
            @Min(value = 1, message = "Choose a day of the week") @Max(value = 7, message = "Choose a day of the week") Integer weeklyOff,
            Boolean active
    ) {}

    /**
     * A staff member with today's record. monthlySalary is null for a Branch Admin (salaries are the
     * Gym Owner's); todayStatus is null when nothing is recorded today.
     */
    @Schema(name = "StaffMemberDto")
    public record StaffMemberDto(Long id, Long branchId, String branchName, String staffType, Long userId, Long trainerId, String name,
                                 String phone, BigDecimal monthlySalary, Integer weeklyOff, boolean active, String todayStatus,
                                 Instant todayCheckIn, Instant todayCheckOut) {}

    /** PUT /manage/staff-members/{id}/days/{date}: times in the gym's time zone; leave clears them. */
    @Schema(name = "StaffDayRequest")
    public record StaffDayRequest(
            @NotBlank(message = "Choose a status")
            @Pattern(regexp = "PRESENT|HALF_DAY|PAID_LEAVE|UNPAID_LEAVE", message = "Choose a status") String status,
            LocalTime checkIn,
            LocalTime checkOut,
            @Size(max = 200, message = "Note can be at most 200 characters") String note
    ) {}

    @Schema(name = "StaffDayDto")
    public record StaffDayDto(Long staffId, LocalDate date, String status, Instant checkIn, Instant checkOut, BigDecimal hours, String note) {}

    @Schema(name = "StaffMonthDto")
    public record StaffMonthDto(String month, StaffMemberDto staff, List<StaffDayDto> days, PayrollRow summary) {}

    /**
     * One staff member's month (D53): payable days = present + paid leave + half days / 2 + unrecorded
     * weekly offs, counted up to today in the current month; salaryDue = salary x payable / days in
     * month, at most the salary. unmarked = counted days with no record that are not weekly offs.
     */
    @Schema(name = "StaffPayrollRow")
    public record PayrollRow(Long staffId, String name, String staffType, String branchName, boolean active, BigDecimal monthlySalary,
                             int daysInMonth, int countedDays, int present, int halfDays, int paidLeave, int unpaidLeave, int weeklyOffs,
                             int unmarked, BigDecimal payableDays, BigDecimal hours, BigDecimal salaryDue) {}

    @Schema(name = "StaffPayrollDto")
    public record PayrollDto(String month, List<PayrollRow> staff, BigDecimal totalSalary, BigDecimal totalDue) {}
}
