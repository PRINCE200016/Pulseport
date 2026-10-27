package com.pulseport.membership.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import com.pulseport.membership.PaymentMode;

import java.math.BigDecimal;

/**
 * Body of POST /manage/members/{id}/memberships/renew-same (D66), optional. amount defaults to the
 * plan's current price; notes record the payment as for any membership.
 */
public record RenewSameRequest(
        @DecimalMin(value = "0.00", message = "Amount cannot be negative")
        @Digits(integer = 8, fraction = 2, message = "Amount must have at most 8 digits and 2 decimals") BigDecimal amount,
        @Size(max = 500, message = "Notes must be at most 500 characters") String notes,
        PaymentMode paymentMode
) {}
