package com.pulseport.branding;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(CloudinaryProperties.class)
public class BrandingConfig {

    @Bean
    public ImageStorage imageStorage(CloudinaryProperties properties, Clock clock) {
        return new CloudinaryImageStorage(properties, clock);
    }
}
