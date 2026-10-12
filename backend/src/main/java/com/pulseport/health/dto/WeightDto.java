package com.pulseport.health.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/** buddyReaction is Pulsy's reply when the weight was just saved (M5.2), else null. */
public record WeightDto(LocalDate date, BigDecimal weightKg, String buddyReaction) {

    public WeightDto(LocalDate date, BigDecimal weightKg) {
        this(date, weightKg, null);
    }
}
