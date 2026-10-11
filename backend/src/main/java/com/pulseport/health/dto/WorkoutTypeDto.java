package com.pulseport.health.dto;

import com.pulseport.health.WorkoutType;

import java.math.BigDecimal;

public record WorkoutTypeDto(Long id, String name, BigDecimal metValue, boolean active) {

    public static WorkoutTypeDto from(WorkoutType type) {
        return new WorkoutTypeDto(type.getId(), type.getName(), type.getMetValue(), Boolean.TRUE.equals(type.getActive()));
    }
}
