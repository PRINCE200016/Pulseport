package com.pulseport.member.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.pulseport.membership.PaymentMode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of PATCH /manage/approvals/{memberId}/approve. startDate defaults to today in the gym's
 * timezone and may be up to 30 days in the past or 90 days in the future. amount and notes record
 * the offline payment.
 */
public record ApproveMemberRequest(
        @NotNull(message = "Membership plan is required") Long planId,
        LocalDate startDate,
        @DecimalMin(value = "0.00", message = "Amount cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals") BigDecimal amount,
        @Size(max = 500, message = "Notes must be at most 500 characters") String notes,
        PaymentMode paymentMode
) {}
