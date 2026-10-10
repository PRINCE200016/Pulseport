package com.pulseport.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "pulseport.otp")
public record OtpProperties(
        String secret,
        long ttlMin,
        int maxAttempts
) {
    public OtpProperties {
        if (ttlMin <= 0) ttlMin = 10;
        if (maxAttempts <= 0) maxAttempts = 5;
    }
}
