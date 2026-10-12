package com.pulseport.buddy;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class BuddyConfig {

    @Bean
    public AiClient aiClient(AiProperties properties) {
        return new GeminiAiClient(properties);
    }
}
