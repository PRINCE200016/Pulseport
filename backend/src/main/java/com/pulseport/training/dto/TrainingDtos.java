package com.pulseport.training.dto;

import com.pulseport.common.PhoneNumbers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.pulseport.common.ValidationPatterns;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Personal training requests and responses (M7.5). */
public final class TrainingDtos {

    private TrainingDtos() {}

    @Schema(name = "TrainerRequest")
    public record TrainerRequest(
            Long branchId,
            @NotBlank(message = "Name is required") @Size(max = 100, message = "Name can be at most 100 characters") String name,
            @JsonDeserialize(using = PhoneNumbers.Json.class) @Pattern(regexp = "^$|" + ValidationPatterns.INDIAN_MOBILE, message = ValidationPatterns.INDIAN_MOBILE_MESSAGE) String phone,
            @Size(max = 100, message = "Speciality can be at most 100 characters") String speciality,
            @NotNull(message = "Commission is required") @DecimalMin(value = "0", message = "Commission is 0 to 100%")
            @DecimalMax(value = "100", message = "Commission is 0 to 100%") @Digits(integer = 3, fraction = 2) BigDecimal commissionPercent,
            Boolean active
    ) {}

    @Schema(name = "TrainerDto")
    public record TrainerDto(Long id, Long branchId, String branchName, String name, String phone, String speciality,
                             BigDecimal commissionPercent, boolean active) {}

    @Schema(name = "PtPackageRequest")
    public record PackageRequest(
            @NotBlank(message = "Name is required") @Size(max = 80, message = "Name can be at most 80 characters") String name,
            @NotNull(message = "Sessions are required") @Min(value = 1, message = "1 to 200 sessions")
            @Max(value = 200, message = "1 to 200 sessions") Integer sessions,
            @NotNull(message = "Validity is required") @Min(value = 1, message = "Valid for 1 to 365 days")
            @Max(value = 365, message = "Valid for 1 to 365 days") Integer validityDays,
            @NotNull(message = "Price is required") @DecimalMin(value = "0.00", message = "Price cannot be negative")
            @Digits(integer = 8, fraction = 2, message = "Price must have at most 8 digits and 2 decimals") BigDecimal price,
            Boolean active
    ) {}

    @Schema(name = "PtPackageDto")
    public record PackageDto(Long id, String name, int sessions, int validityDays, BigDecimal price, boolean active) {}

    /** POST /manage/members/{id}/pt-packages: amount defaults to the package price, startDate to today. */
    @Schema(name = "SellPtPackageRequest")
    public record SellRequest(
            @NotNull(message = "Choose a package") Long packageId,
            Long trainerId,
            LocalDate startDate,
            @DecimalMin(value = "0.00", message = "Amount cannot be negative")
            @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals") BigDecimal amount
    ) {}

    /** POST /manage/member-pt-packages/{id}/sessions: date defaults to today; trainer to the package's trainer. */
    @Schema(name = "PtSessionRequest")
    public record SessionRequest(LocalDate date, Long trainerId, @Size(max = 200, message = "Note can be at most 200 characters") String note) {}

    @Schema(name = "MemberPtPackageDto")
    public record MemberPackageDto(Long id, Long gymId, Long memberId, Long packageId, String packageName, Long trainerId, String trainerName,
                                   int sessionsTotal, int sessionsUsed, int sessionsLeft, LocalDate startDate, LocalDate endDate,
                                   BigDecimal amount, String status, boolean expired, LocalDate lastSession) {}

    @Schema(name = "TrainerSummaryRow")
    public record SummaryRow(Long trainerId, String trainerName, String branchName, long sessions, long packagesSold,
                             BigDecimal salesAmount, BigDecimal commissionPercent, BigDecimal commission) {}

    @Schema(name = "TrainerSummaryDto")
    public record SummaryDto(String month, List<SummaryRow> trainers, long totalSessions, BigDecimal totalSales, BigDecimal totalCommission) {}
}
