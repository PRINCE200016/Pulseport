package com.pulseport.registration.dto;

/** Response of GET /public/gym-registration/{token}; an invalid token returns 404 instead. */
public record RegistrationLinkResponse(boolean valid) {}
