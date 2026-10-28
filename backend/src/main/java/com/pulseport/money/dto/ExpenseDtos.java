package com.pulseport.money.dto;

import com.pulseport.money.ExpenseCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** Owner expenses (D83). */
public final class ExpenseDtos {

    private ExpenseDtos() {}

    /** branchId null: a gym-wide expense. date: at most today in the gym's time zone. */
    @Schema(name = "ExpenseRequest")
    public record ExpenseRequest(
            @NotNull LocalDate date,
            Long branchId,
            @NotNull ExpenseCategory category,
            @NotNull @DecimalMin(value = "0.01") @DecimalMax(value = "99999999.99") @Digits(integer = 8, fraction = 2) BigDecimal amount,
            @Size(max = 300) String note) {}

    /** branchName null for a gym-wide expense. */
    @Schema(name = "ExpenseDto")
    public record ExpenseDto(Long id, LocalDate date, Long branchId, String branchName, ExpenseCategory category, BigDecimal amount,
                             String note, Instant createdAt, Instant updatedAt) {}
}
