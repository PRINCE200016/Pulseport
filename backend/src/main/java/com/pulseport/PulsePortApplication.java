package com.pulseport;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;

@SpringBootApplication
@EnableCaching
public class PulsePortApplication {

    public static void main(String[] args) {
        SpringApplication.run(PulsePortApplication.class, args);
    }
}
