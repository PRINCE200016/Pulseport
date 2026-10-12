package com.pulseport.buddy.ai;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class AiConfig {

    /** Gemini (D35); tests replace it with a fake so CI never calls the provider. */
    @Bean
    public AiClient aiClient(AiProperties properties) {
        return new GeminiAiClient(properties);
    }
}
