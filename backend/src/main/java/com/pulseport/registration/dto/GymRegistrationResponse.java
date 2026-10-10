package com.pulseport.registration.dto;

import com.pulseport.gym.GymStatus;

/** Result of a gym registration. Codes are issued only on approval (BR-04), so none are returned. */
public record GymRegistrationResponse(String gymName, GymStatus status) {}
