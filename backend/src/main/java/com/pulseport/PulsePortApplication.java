package com.pulseport;

import com.pulseport.auth.OtpProperties;
import com.pulseport.security.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.context.annotation.Bean;

import java.time.Clock;

// Authentication is JWT only: no in-memory user, so no generated password is printed to the log
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableCaching
@EnableAsync
@EnableConfigurationProperties({JwtProperties.class, OtpProperties.class})
public class PulsePortApplication {

    public static void main(String[] args) {
        SpringApplication.run(PulsePortApplication.class, args);
    }

    /** Inject a real UTC clock; tests override this with a fixed clock. */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
