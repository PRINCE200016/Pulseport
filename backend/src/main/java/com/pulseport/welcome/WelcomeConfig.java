package com.pulseport.welcome;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(MarketingProperties.class)
public class WelcomeConfig {
}
