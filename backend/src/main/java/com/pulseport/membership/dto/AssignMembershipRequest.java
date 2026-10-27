package com.pulseport.membership.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.pulseport.membership.PaymentMode;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Body of POST /manage/members/{id}/memberships (assign or renew). startDate defaults to the day
 * after the member's paid-up coverage ends, or today if they have none; it must not overlap an
 * ACTIVE membership. An amount above zero is a payment: paymentMode (default CASH) and a receipt
 * number are recorded with it (D70).
 */
public record AssignMembershipRequest(
        @NotNull(message = "Membership plan is required") Long planId,
        LocalDate startDate,
        @DecimalMin(value = "0.00", message = "Amount cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals") BigDecimal amount,
        @Size(max = 500, message = "Notes must be at most 500 characters") String notes,
        PaymentMode paymentMode
) {}
