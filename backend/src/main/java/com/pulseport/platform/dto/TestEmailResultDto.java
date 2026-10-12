package com.pulseport.platform.dto;

/**
 * Result of POST /platform/settings/test-email. to is the masked recipient when delivered; reason is
 * the provider's explanation when not (never the API key or request headers).
 */
public record TestEmailResultDto(boolean delivered, String provider, String to, String reason) {}
