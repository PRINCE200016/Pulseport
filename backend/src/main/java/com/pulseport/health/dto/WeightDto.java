package com.pulseport.health.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record WeightDto(LocalDate date, BigDecimal weightKg) {}
